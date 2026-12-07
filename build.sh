# Run with: sh projects/kenkoku-plugin/build.sh [Maven options]
# Uses the caller's JDK and Maven. Builds only; deployment is manual.
set -eu

cd -- "$(dirname -- "$0")"
exec mvn -B -DskipTests "$@" package
