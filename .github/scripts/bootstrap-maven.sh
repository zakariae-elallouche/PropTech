#!/usr/bin/env bash
set -u

for attempt in 1 2 3; do
  if bash ./mvnw --version; then
    exit 0
  fi

  if [[ "$attempt" -lt 3 ]]; then
    delay=$((attempt * 5))
    echo "Maven Central unavailable; retrying wrapper bootstrap ($attempt/3) in ${delay}s."
    sleep "$delay"
  fi
done

echo "Maven Wrapper could not be bootstrapped after 3 attempts." >&2
exit 1
