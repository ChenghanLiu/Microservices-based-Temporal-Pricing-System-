#!/usr/bin/env python3
"""Verify the live promotion -> outbox -> Kafka -> expander workflow.

Run after docker compose up --wait. Uses the administrator configured in --env-file
and creates a temporary ROLE_USER database fixture account and promotion. The account
copies the administrator's existing BCrypt hash inside MySQL; no password/hash is
printed. The fixture account is removed in finally; promotion/audit records remain.
Fixture provisioning is test setup, not an application registration feature.
No third-party Python packages.
"""

import argparse
from contextlib import contextmanager
from datetime import datetime, timedelta, timezone
import json
import os
import re
from pathlib import Path
import subprocess
import sys
import time
from uuid import UUID, uuid4

from smoke import SmokeFailure, check, expect, iso, load_env


PROJECT = Path(__file__).resolve().parents[1]


def compose(args, service, command, input_text=None):
    invocation = ["docker", "compose"]
    if args.env_file:
        invocation += ["--env-file", str(Path(args.env_file).resolve())]
    invocation += ["exec", "-T", service, *command]
    try:
        result = subprocess.run(invocation, cwd=PROJECT, input=input_text,
                                capture_output=True, text=True, timeout=30, check=False)
    except (OSError, subprocess.TimeoutExpired) as error:
        raise SmokeFailure(f"Cannot query the Compose {service} service") from error
    # Do not print command/environment/database diagnostics that might contain secrets.
    check(result.returncode == 0, f"Compose {service} database command failed (exit {result.returncode})")
    return result.stdout.strip()


@contextmanager
def creator_account(args, administrator):
    username = "smoke_creator_" + uuid4().hex
    # Hex literal avoids quoting an environment-supplied username in SQL. Only the
    # BCrypt hash is copied, and the new account always has the unprivileged role.
    administrator_hex = administrator.encode("utf-8").hex()
    username_hex = username.encode("utf-8").hex()
    sql = (
        "INSERT INTO users (username, password, role) "
        f"SELECT CONVERT(0x{username_hex} USING utf8mb4), password, 'ROLE_USER' FROM users "
        f"WHERE username = CONVERT(0x{administrator_hex} USING utf8mb4);\n"
        f"SELECT COUNT(*) FROM users WHERE username = CONVERT(0x{username_hex} USING utf8mb4) AND role = 'ROLE_USER';\n"
    )
    inserted = False
    try:
        result = compose(args, "mysql", ["sh", "-c",
                         'MYSQL_PWD="$MYSQL_PASSWORD" exec mysql -ufoodapp -N -B foodapp'], sql)
        check(result == "1", "Could not provision a unique unprivileged smoke creator")
        inserted = True
        yield username
    finally:
        if inserted:
            check(re.fullmatch(r"smoke_creator_[0-9a-f]{32}", username) is not None,
                  "Refusing to delete an account outside the generated smoke fixture namespace")
            username_hex = username.encode("utf-8").hex()
            remaining = compose(args, "mysql", ["sh", "-c",
                    'MYSQL_PWD="$MYSQL_PASSWORD" exec mysql -ufoodapp -N -B foodapp'],
                    "DELETE FROM users WHERE username = CONVERT(0x" + username_hex +
                    " USING utf8mb4) AND role = 'ROLE_USER';\n"
                    "SELECT COUNT(*) FROM users WHERE username = CONVERT(0x" + username_hex +
                    " USING utf8mb4);\n")
            check(remaining == "0", "Temporary smoke fixture account was not removed")


def projection(args, promotion_id):
    # The server-generated ID is parsed before being placed in a SQL literal.
    identifier = str(UUID(promotion_id))
    sql = (
        "SELECT json_build_object("
        "'sliceCount', (SELECT count(*) FROM time_slice "
        f"WHERE promotion_id = '{identifier}'::uuid), "
        "'version', (SELECT last_processed_version FROM expander_tracker "
        f"WHERE promotion_id = '{identifier}'::uuid), "
        "'status', (SELECT status FROM expander_tracker "
        f"WHERE promotion_id = '{identifier}'::uuid), "
        "'sliceVersionCount', (SELECT count(DISTINCT version) FROM time_slice "
        f"WHERE promotion_id = '{identifier}'::uuid), "
        "'sliceVersion', (SELECT min(version) FROM time_slice "
        f"WHERE promotion_id = '{identifier}'::uuid))::text;"
    )
    return json.loads(compose(args, "postgres", ["psql", "-U", "foodapp", "-d", "expander_db", "-tAc", sql]))


def wait_for_projection(args, promotion_id, version, count, status):
    deadline = time.monotonic() + args.timeout
    last = None
    while time.monotonic() < deadline:
        last = projection(args, promotion_id)
        if last.get("version") == version and last.get("sliceCount") == count and last.get("status") == status:
            if count:
                check(last.get("sliceVersionCount") == 1 and last.get("sliceVersion") == version,
                      "Expanded slices do not carry the published promotion version")
            return last
        time.sleep(1)
    raise SmokeFailure(f"Promotion Kafka projection did not reach version={version}, slices={count}, "
                       f"status={status} in {args.timeout}s (last: {last})")


def run(args):
    if args.env_file:
        load_env(args.env_file)
    administrator = os.environ.get("BOOTSTRAP_ADMIN_USERNAME", os.environ.get("ADMIN_USERNAME", "admin"))
    password = os.environ.get("BOOTSTRAP_ADMIN_PASSWORD", os.environ.get("ADMIN_PASSWORD"))
    check(bool(password), "Set BOOTSTRAP_ADMIN_PASSWORD or ADMIN_PASSWORD, or pass --env-file")
    reader = args.reader.rstrip("/")
    promotions = args.promotions.rstrip("/") + "/api/promotions"

    def login(username):
        token = expect(reader + "/api/auth/login", 200, method="POST",
                       body={"username": username, "password": password})
        check(isinstance(token, str) and token.count(".") == 2, "Login did not return a JWT")
        return token

    expect(promotions + "/all", 401)
    admin_token = login(administrator)
    with creator_account(args, administrator) as creator:
        creator_token = login(creator)
        print("PASS: reader-issued JWTs authenticate separate creator and administrator identities", flush=True)
        result = verify_promotion(args, promotions, creator, creator_token, administrator, admin_token)
    print("PASS: temporary database fixture account removed; promotion/audit records retained", flush=True)
    print(json.dumps(result), flush=True)


def verify_promotion(args, promotions, creator, creator_token, administrator, admin_token):
    start = (datetime.now(timezone.utc) + timedelta(days=1)).replace(hour=0, minute=0, second=0, microsecond=0)
    created = expect(promotions + "/create", 201, method="POST", token=creator_token, body={
        "name": "Kafka smoke " + uuid4().hex,
        "description": "Live publication and rollback verification; retained for audit",
        "createdBy": "forged-client-actor",
        "startDate": iso(start),
        "endDate": iso(start + timedelta(days=2)),
        "rules": {
            "schedule_rules": {"timezone": "UTC", "recurrence": {"type": "DAILY"},
                               "intraday_windows": [{"start_time": "10:00:00", "end_time": "12:00:00"}]},
            "effect": {"type": "PERCENTAGE_OFF_ORDER", "value": 10},
            "stacking_rules": {"priority": 1, "behavior": "EXCLUSIVE"}
        }
    })
    identifier = str(UUID(created["id"]))
    endpoint = promotions + "/" + identifier
    detail = expect(endpoint, 200, token=creator_token)
    check(detail["createdBy"] == creator, "Promotion actor was taken from untrusted client input")

    submitted = expect(endpoint + "/submit", 200, method="POST", token=creator_token)
    check(submitted["status"] == "SUBMITTED", "Promotion was not submitted")
    expect(endpoint + "/approve", 403, method="POST", token=creator_token)
    approved = expect(endpoint + "/approve", 200, method="POST", token=admin_token)
    check(approved["status"] == "APPROVED", "Promotion was not approved")
    expect(endpoint + "/publish", 403, method="POST", token=creator_token)
    published = expect(endpoint + "/publish", 200, method="POST", token=admin_token)
    check(published["status"] == "PUBLISHED" and published["version"] == 4,
          "Published state/version is incorrect")
    check(published["publishedBy"] == administrator, "Publisher audit identity does not match the JWT")
    expanded = wait_for_projection(args, identifier, published["version"], 2, "ACTIVE")
    print("PASS: authenticated create -> submit -> approve -> publish -> outbox -> Kafka -> two PostgreSQL time slices", flush=True)

    rolled_back = expect(endpoint + "/rollback", 200, method="POST", token=admin_token)
    check(rolled_back["status"] == "ROLLED_BACK" and rolled_back["version"] == 5,
          "Rollback state/version is incorrect")
    removed = wait_for_projection(args, identifier, rolled_back["version"], 0, "DELETED")
    print("PASS: rollback event advances tracker version and removes all promotion slices", flush=True)
    return {"status": "passed", "promotionId": identifier, "creator": creator,
            "publishedProjection": expanded, "rollbackProjection": removed}


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--env-file", help="Compose .env file; existing environment wins")
    parser.add_argument("--reader", default=os.environ.get("PRICE_READER_URL", "http://localhost:8900"))
    parser.add_argument("--promotions", default=os.environ.get("PROMOTION_SERVICE_URL", "http://localhost:8901"))
    parser.add_argument("--timeout", type=int, default=90, help="Seconds allowed per asynchronous projection")
    args = parser.parse_args()
    try:
        run(args)
    except (SmokeFailure, KeyError, TypeError, ValueError, OSError) as error:
        print(f"FAIL: {error}", file=sys.stderr)
        return 1
    return 0


if __name__ == "__main__":
    sys.exit(main())
