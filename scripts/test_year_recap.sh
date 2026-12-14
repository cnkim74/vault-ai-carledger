#!/bin/bash
# 연간 결산 계산(ios/Vault/YearRecap.swift) 검증 — 앱 타깃과 무관하게 맥에서 바로 컴파일해 실행한다.
set -euo pipefail
cd "$(dirname "$0")/.."
out="$(mktemp -d)/year_recap_test"
swiftc -o "$out" \
  ios/Vault/Models.swift ios/Vault/L10n.swift ios/Vault/YearRecap.swift \
  scripts/year_recap_test/main.swift
"$out"
