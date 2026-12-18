#!/usr/bin/env bash
# One-time local setup: make the Gradle wrapper executable and create the first git commit.
# Usage (from repo root):  bash scripts/init-repo.sh
set -euo pipefail
cd "$(dirname "$0")/.."

chmod +x gradlew
# The CI workflow ships in ci/ (remote tooling can't write .github/); install it on first run.
if [ ! -f .github/workflows/android.yml ]; then
  mkdir -p .github/workflows
  cp ci/android.yml .github/workflows/android.yml
fi
if [ ! -d .git ]; then
  git init -b main
fi
git add -A
# Record the executable bit in the index too, so CI checkouts can run ./gradlew.
git update-index --chmod=+x gradlew
git commit -m "Initial commit: Mầm English MVP (Compose, FSRS-6, IPA, Cambridge links)"
echo
echo "Done. Next: create an empty GitHub repo, then:"
echo "  git remote add origin git@github.com:<you>/mam-english.git && git push -u origin main"
