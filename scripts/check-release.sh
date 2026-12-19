#!/usr/bin/env bash
# Run in the checked-out release commit, after fetching main and tags.
set -euo pipefail
tag=${1:?Expected an existing vMAJOR.MINOR.PATCH tag}
component='(0|[1-9][0-9]*)'
[[ $tag =~ ^v${component}\.${component}\.${component}$ ]] || { echo "Invalid stable tag"; exit 1; }
version=$(sed -n 's/^workoutVersionName=//p' gradle.properties)
[[ $tag == "v$version" ]] || { echo "Tag differs from configured version"; exit 1; }
[[ $(git rev-parse "refs/tags/$tag^{commit}") == "$(git rev-parse HEAD)" ]] ||
    { echo "Tag does not identify this commit"; exit 1; }
git merge-base --is-ancestor HEAD origin/main || { echo "Commit is outside main"; exit 1; }
