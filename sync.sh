#!/bin/bash
# Copies the game (single source of truth: ../rush-ios/App/index.html) into the assets and pushes to the CI repo.
# Usage: ./sync.sh ["commit message"]   then: gh workflow run build.yml -R cragentsgh/rush-android-build -f build_no=N
set -euo pipefail
cd "$(dirname "$0")"
cp ../rush-ios/App/index.html app/src/main/assets/index.html
git add -A
git commit -q -m "${1:-sync game}" -m "Co-Authored-By: Jude (Android Lead) <jude@leetcode.algofunds.in>" || true
secret run -e GH_TOKEN=GITHUB_CRAGENTS_TOKEN -- sh -c 'git -c credential.helper= -c credential.helper="!f(){ echo username=x-access-token; echo password=\$GH_TOKEN; };f" push build HEAD:main'
