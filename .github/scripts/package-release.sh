# Run with bash after mvn clean verify.
set -euo pipefail
jars=(target/kenkoku-plugin-*.jar)
if [[ ${#jars[@]} != 1 || ! -f ${jars[0]} ]]; then
  echo "Expected exactly one verified plugin JAR" >&2
  exit 1
fi

jar=${jars[0]}
version=$(unzip -p "$jar" plugin.yml | awk '$1 == "version:" {print $2}')
if [[ ! $version =~ ^[0-9]+\.[0-9]+\.[0-9]+(-SNAPSHOT)?$ || $jar != "target/kenkoku-plugin-$version.jar" ]]; then
  echo "Expected matching X.Y.Z versions in the filename and plugin.yml" >&2
  exit 1
fi

if [[ ${GITHUB_REF_TYPE:-} == tag && ${GITHUB_REF_NAME:-} != "v$version" ]]; then
  echo "Release tag does not match plugin version $version" >&2
  exit 1
fi

mkdir target/release
cp "$jar" target/release/
scripts=(skript/kenkoku-*.sk)
zip -qj "target/release/kenkoku-skript-$version.zip" "${scripts[@]}"
cd target/release
unzip -tq "kenkoku-skript-$version.zip"
diff -u <(printf '%s\n' "${scripts[@]##*/}" | sort) <(unzip -Z1 "kenkoku-skript-$version.zip" | sort)
sha256sum "kenkoku-plugin-$version.jar" "kenkoku-skript-$version.zip" > SHA256SUMS
sha256sum -c SHA256SUMS
