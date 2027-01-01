#!/bin/sh
# sh load-test/run.sh [phones | test]   (10000 phones when not given)
set -eu
repo=$(cd "$(dirname "$0")/.." && pwd)
# a copy of the last commit, so that nothing here touches the build in backend/
build="$repo/load-test/target/$(git -C "$repo" rev-parse --short HEAD)"
mkdir -p "$build/backend/src/test/java"
git -C "$repo" archive HEAD backend | tar -x -C "$build"
cp -R "$repo/load-test/java/." "$build/backend/src/test/java/"
cd "$build/backend"
if [ "${1:-}" = test ]; then
    exec ./mvnw -q test -Dtest='app.loadtest.*Test'
fi
exec ./mvnw -q -DskipTests package exec:exec -Dexec.executable=java -Dexec.classpathScope=test \
    -Dexec.args="-cp %classpath app.loadtest.LoadTest ${1:-10000}"
