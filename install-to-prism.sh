#!/usr/bin/env bash
# Builds the mod and puts it in the Prism 26.3 instance, replacing the previous build.
# Also adds Fabric API if the instance doesn't have it. Close Minecraft first.
set -euo pipefail
cd "$(dirname "$(readlink -f "$0")")"

MODS="${PRISM_MODS:-$HOME/.local/share/PrismLauncher/instances/26.3/minecraft/mods}"
[ -d "$MODS" ] || { echo "Mods folder not found: $MODS" >&2; exit 1; }

./gradlew "$@" build  # any options given to this script go to Gradle

version=$(sed -n 's/^version=//p' gradle.properties)
jar="build/libs/fpvdrone-$version.jar"
[ -f "$jar" ] || { echo "Build did not produce $jar" >&2; exit 1; }

shopt -s nullglob
rm -f -- "$MODS"/fpvdrone-*.jar
cp -- "$jar" "$MODS/"

have=("$MODS"/fabric-api-*.jar)
if [ ${#have[@]} -eq 0 ]; then
	cp -- ../prism-mods/fabric-api-*.jar "$MODS/"
fi

echo "Installed. Mods folder now has:"
ls -1 "$MODS"
