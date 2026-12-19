#!/usr/bin/env bash
# All refs in this test belong to a disposable repository with no remote.
set -euo pipefail
check="$(cd "$(dirname "$0")" && pwd)/check-release.sh"
fixture=$(mktemp -d)
trap 'rm -rf "$fixture"' EXIT
cd "$fixture"
git init --quiet -b main
git config user.name 'Fixture'
git config user.email 'fixture@example.invalid'
echo 'workoutVersionName=1.2.3' > gradle.properties
git add gradle.properties
git commit -qm baseline
git update-ref refs/remotes/origin/main HEAD
git tag v1.2.3
bash "$check" v1.2.3
reject() {
    if bash "$check" "$1"; then
        echo "Unexpectedly accepted $1" >&2
        exit 1
    fi
}
reject v1.2.3-rc.1
reject v01.2.3
reject v1.2.2
git switch -qc development
git commit --allow-empty -qm unreleased
reject v1.2.3
echo 'workoutVersionName=1.2.4' > gradle.properties
git commit -qam next
git tag v1.2.4
reject v1.2.4
