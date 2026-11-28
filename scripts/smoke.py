#!/usr/bin/env python3
"""Verify the running stack through HTTP. Creates two uniquely scoped audit records.

Run after docker compose up --wait. Set BOOTSTRAP_ADMIN_USERNAME and
BOOTSTRAP_ADMIN_PASSWORD, or pass --env-file .env. No third-party packages needed.
"""

import argparse
from datetime import datetime, timedelta, timezone
import json
import os
from pathlib import Path
import sys
import time
from urllib.error import HTTPError, URLError
from urllib.parse import urlencode
from urllib.request import Request, urlopen
from uuid import uuid4


class SmokeFailure(RuntimeError):
    pass


def load_env(path):
    """Read simple KEY=value Compose env files without evaluating shell syntax."""
    for line in Path(path).read_text(encoding="utf-8-sig").splitlines():
        line = line.strip()
        if not line or line.startswith("#"):
            continue
        if "=" not in line:
            raise SmokeFailure("Env file must contain KEY=value lines")
        key, value = line.split("=", 1)
        value = value.strip()
        if len(value) >= 2 and value[0] == value[-1] and value[0] in "\"'":
            value = value[1:-1]
        os.environ.setdefault(key.strip(), value)


def request(url, method="GET", body=None, token=None):
    headers = {"Accept": "application/json"}
    data = None
    if body is not None:
        data = json.dumps(body).encode("utf-8")
        headers["Content-Type"] = "application/json"
    if token:
        headers["Authorization"] = "Bearer " + token
    req = Request(url, data=data, headers=headers, method=method)
    try:
        with urlopen(req, timeout=10) as response:
            status, raw = response.status, response.read().decode("utf-8")
    except HTTPError as error:
        status, raw = error.code, error.read().decode("utf-8")
    except (URLError, TimeoutError) as error:
        raise SmokeFailure("Cannot reach " + url.split("?")[0]) from error
    try:
        payload = json.loads(raw) if raw else None
    except json.JSONDecodeError:
        payload = raw
    return status, payload


def check(condition, message):
    if not condition:
        raise SmokeFailure(message)


def expect(url, status, **kwargs):
    actual, payload = request(url, **kwargs)
    check(actual == status, f"{kwargs.get('method', 'GET')} {url.split('?')[0]}: expected HTTP {status}, got {actual}")
    return payload


def iso(value):
    return value.isoformat(timespec="seconds").replace("+00:00", "Z")


def wait_for_price(url, token, cents, timeout):
    deadline = time.monotonic() + timeout
    last = None
    while time.monotonic() < deadline:
        status, payload = request(url, token=token)
        if status == 200 and isinstance(payload, dict):
            last = payload.get("effectivePriceCent")
            if last == cents:
                return payload
        elif status not in (404, 204, 503):
            raise SmokeFailure(f"Price projection returned unexpected HTTP {status}")
        time.sleep(1)
    raise SmokeFailure(f"Kafka/MySQL/Redis projection did not reach {cents} cents in {timeout}s (last amount: {last})")


def run(args):
    if args.env_file:
        load_env(args.env_file)
    username = os.environ.get("BOOTSTRAP_ADMIN_USERNAME", os.environ.get("ADMIN_USERNAME", "admin"))
    password = os.environ.get("BOOTSTRAP_ADMIN_PASSWORD", os.environ.get("ADMIN_PASSWORD"))
    check(bool(password), "Set BOOTSTRAP_ADMIN_PASSWORD or ADMIN_PASSWORD, or pass --env-file")
    reader = args.reader.rstrip("/")
    base = args.base.rstrip("/") + "/api/base-price-requests"

    expect(reader + "/api/prices/smoke/history", 401)
    expect(base + "/1", 401)
    token = expect(reader + "/api/auth/login", 200, method="POST",
                   body={"username": username, "password": password})
    check(isinstance(token, str) and token.count(".") == 2, "Login did not return a JWT")
    print("PASS: authentication and unauthenticated access denial", flush=True)

    sku = int(uuid4().hex[:14], 16) + 1  # Positive and well within signed BIGINT.
    start = datetime.now(timezone.utc).replace(microsecond=0) - timedelta(hours=2)
    second_start = start + timedelta(hours=1)
    at = second_start + timedelta(minutes=15)
    scope = {"tenantId": 1, "storeId": 10, "skuId": sku, "userSegId": 0, "channelId": 1}
    query = scope | {"at": iso(at)}
    current_url = reader + "/api/prices/current?" + urlencode(query)

    def create_and_approve(price, effective_at):
        created = expect(base, 201, method="POST", token=token, body=scope | {
            "startAtUtc": iso(effective_at), "basePrice": price, "currency": "CAD",
            "reason": "Automated smoke verification"})
        check(created.get("status") == "SUBMITTED", "Create did not submit a request")
        approved = expect(base + f"/{created['id']}/transitions", 200, method="POST", token=token,
                          body={"event": "APPROVE", "expectedVersion": created["version"]})
        check(approved.get("status") == "APPROVED", "Approval did not update status")
        check(approved["version"] > created["version"], "Approval did not advance optimistic version")
        return created, approved

    first, _ = create_and_approve("10.00", start)
    projected = wait_for_price(current_url, token, 1000, args.timeout)
    for _ in range(3):
        check(expect(current_url, 200, token=token) == projected, "Cached price changed unexpectedly")
    print("PASS: approval -> outbox -> Kafka -> MySQL -> authenticated Redis-backed reads", flush=True)

    second, _ = create_and_approve("12.50", second_start)
    expect(base + f"/{second['id']}/transitions", 409, method="POST", token=token,
           body={"event": "APPROVE", "expectedVersion": second["version"]})
    updated = wait_for_price(current_url, token, 1250, args.timeout)
    for _ in range(3):
        check(expect(current_url, 200, token=token) == updated, "Updated cache round-trip failed")

    old_url = reader + "/api/prices/current?" + urlencode(scope | {"at": iso(start + timedelta(minutes=30))})
    old = expect(old_url, 200, token=token)
    check(old["effectivePriceCent"] == 1000, "Old effective price was overwritten")
    check(old["endAtUtc"] == iso(second_start), "Old interval was not closed at the new start")
    check(updated["startAtUtc"] == iso(second_start) and updated["endAtUtc"] is None,
          "New interval boundaries are incorrect")
    history = expect(reader + f"/api/prices/{sku}/history", 200, token=token)
    check(len(history) == 2, "History must contain exactly two intervals for this smoke SKU")
    check([entry["effectivePriceCent"] for entry in history] == [1000, 1250], "History order or amounts are incorrect")
    timeline = expect(reader + "/api/prices/timeline?" + urlencode(scope | {
        "from": iso(start), "to": iso(at + timedelta(minutes=1)), "limit": 100}), 200, token=token)
    check([entry["intervalId"] for entry in timeline] == [entry["intervalId"] for entry in history],
          "Scoped timeline and price history disagree")
    print("PASS: history preservation, half-open boundaries, stale-version rejection and cache invalidation", flush=True)
    print(json.dumps({"status": "passed", "skuId": sku,
                      "requestIds": [first["id"], second["id"]], "historyIntervals": len(history)}), flush=True)


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--env-file", help="Optional Compose .env file; existing environment wins")
    parser.add_argument("--reader", default=os.environ.get("PRICE_READER_URL", "http://localhost:8900"))
    parser.add_argument("--base", default=os.environ.get("BASE_PRICE_URL", "http://localhost:8903"))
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
