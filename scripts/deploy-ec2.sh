#!/usr/bin/env bash
set -euo pipefail
cd "$HOME/temporal-pricing"
prefix="${1:?image prefix required}"
tag="${2:?commit SHA required}"
[[ "$prefix" =~ ^ghcr.io/[a-z0-9_./-]+$ ]] || exit 2
[[ "$tag" =~ ^[a-f0-9]{40}$ ]] || exit 2
test -f .env || { echo 'Create the server .env first (see README).'; exit 1; }
export IMAGE_PREFIX="$prefix" IMAGE_TAG="$tag"
previous="$(cat .deployed-image-tag 2>/dev/null || true)"
docker compose pull
if docker compose up -d --no-build --wait --wait-timeout 300 && python3 scripts/smoke.py --env-file .env && python3 scripts/smoke-promotions.py --env-file .env; then
  printf '%s\n' "$tag" > .deployed-image-tag
else
  echo 'Deployment failed; attempting to restore the previous application images.' >&2
  if [[ "$previous" =~ ^[a-f0-9]{40}$ ]]; then
    export IMAGE_TAG="$previous"
    docker compose up -d --no-build --wait --wait-timeout 300
  fi
  exit 1
fi
