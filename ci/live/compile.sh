set -euo pipefail
out="$RUNNER_TEMP/mcperks-live"
mkdir -p "$out/classes"
api=$(find ~/.m2/repository/org/spigotmc/spigot-api/26.4-R0.1-SNAPSHOT -name '*-SNAPSHOT.jar' -print -quit)
test -f "$api"
plugin=MCPerks/target/MCPerks.jar
unzip -tq "$plugin"
sha256sum "$plugin"
if unzip -Z1 "$plugin" | grep -E '(^|/)mcperks/tests/|^live/'; then
    echo "Test classes leaked into MCPerks.jar" >&2
    exit 1
fi
# Snapshot coordinates alone do not identify the embedded AdvancedCore build.
if metadata=$(unzip -p "$plugin" advancedcoreversion.yml 2>/dev/null); then
    echo "Bundled AdvancedCore"
    awk '/^(version|time|buildnumber):/ {print}' <<< "$metadata"
else
    echo "AdvancedCore build metadata unavailable"
fi
javac --release 21 -proc:none -classpath "$api:$plugin" -d "$out/classes" ci/live/src/test/java/com/bencodez/mcperks/tests/live/*.java
jar cf "$out/LiveProbe.jar" -C "$out/classes" . -C ci/live plugin.yml
