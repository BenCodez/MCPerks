"""Boot one disposable, loopback-only server per scenario, always tear down."""
from concurrent.futures import ThreadPoolExecutor
from pathlib import Path
import json
import os
import queue
import re
import shutil
import subprocess
import sys
import threading
import time

from client import play
from prepare import ROOT


def legacy_resource(name):
    ref = "8e733afcade26917357cd63660ee030dd4a157f2"
    return subprocess.check_output(
        ["git", "show", f"{ref}:MCPerks/src/main/resources/{name}"], text=True)


def fixture(directory):
    plugins = directory / "plugins"
    perks = plugins / "MCPerks/Perks"
    perks.mkdir(parents=True)
    shutil.copy("MCPerks/target/MCPerks.jar", plugins)
    shutil.copy(ROOT / "LiveProbe.jar", plugins)
    resources = Path("MCPerks/src/main/resources")
    config = (resources / "Config.yml").read_text()
    (plugins / "MCPerks/Config.yml").write_text(config)
    grant = (resources / "Perks/TempPermission.yml").read_text()
    (perks / "LiveGrant.yml").write_text(grant.replace("MCPerks.test", "live.temporary"))
    (directory / "eula.txt").write_text("eula=true\n")
    players = [{"uuid": "a3fee217-77dc-343c-9975-9cf4c124f713", "name": "PerkTester"}]
    if directory.name == "multiplayer":
        players.append({"uuid": "d4b09076-a073-32cf-aa68-52fdcc36f7d3", "name": "PerkSecond"})
    (directory / "whitelist.json").write_text(json.dumps(players))
    (directory / "server.properties").write_text("""server-ip=127.0.0.1
server-port=25565
online-mode=false
white-list=true
enforce-secure-profile=false
network-compression-threshold=-1
enable-rcon=false
enable-query=false
spawn-protection=0
view-distance=3
simulation-distance=3
level-type=minecraft:flat
generator-settings={"layers":[{"block":"minecraft:bedrock","height":1},{"block":"minecraft:grass_block","height":3}],"biome":"minecraft:plains"}
difficulty=peaceful
generate-structures=false
""")


def boot(directory, scenario):
    spigot = (ROOT / "platform").read_text().strip() == "spigot"
    # Use the same heap and native runner CPU count on both servers.
    options = ["-Xms512M", "-Xmx2G"]
    command = ["java", *options, "-Dlive.scenario=" + scenario, "-jar", str(ROOT / "server.jar")]
    if spigot:
        command.append("--nojline")
    command.append("nogui")
    lines = queue.Queue()
    controls = queue.Queue()
    interact = None
    log_path = ROOT / f"{directory.name}-{scenario}.log"
    with subprocess.Popen(command, cwd=directory, stdin=subprocess.PIPE, stdout=subprocess.PIPE,
                          stderr=subprocess.STDOUT, text=True, errors="replace") as server:
        def capture():
            with log_path.open("w") as log:
                for line in server.stdout:
                    log.write(line)
                    print(line, end="", flush=True)
                    lines.put(line)
                lines.put(None)

        reader = threading.Thread(target=capture, daemon=True)
        reader.start()
        pool = ThreadPoolExecutor(max_workers=2)
        clients = []
        deadline = time.monotonic() + 300
        passed = False
        try:
            while time.monotonic() < deadline:
                for client in clients:
                    if client.done():
                        client.result()
                        raise RuntimeError("player left")
                try:
                    line = lines.get(timeout=1)
                except queue.Empty:
                    continue
                if line is None:
                    raise RuntimeError("server stopped before completing " + scenario)
                if "PROBE_FAILED" in line or "Could not pass event" in line or "Error occurred while enabling" in line:
                    raise RuntimeError(line)
                if not clients and "Done (" in line and "For help" in line:
                    clients.append(pool.submit(play, ROOT, controls))
                    if scenario == "multiplayer":
                        clients.append(pool.submit(play, ROOT, queue.Queue(), "PerkSecond", 2))
                    deadline = time.monotonic() + 75
                if clients and "[LiveProbe] PROBE_ACTION " in line:
                    interact = interact or controls.get(timeout=5)
                    interact(line.split("PROBE_ACTION ", 1)[1].strip())
                if clients and "[LiveProbe] PROBE_PASSED " + scenario in line:
                    passed = True
                    break
            if not passed:
                raise TimeoutError(scenario)
        finally:
            forced = False
            if server.poll() is None:
                try:
                    server.stdin.write("stop\n")
                    server.stdin.flush()
                    server.wait(timeout=90)
                except (BrokenPipeError, subprocess.TimeoutExpired):
                    server.kill()
                    server.wait()
                    forced = True
            reader.join(timeout=10)
            pool.shutdown(wait=True)
            if forced:
                raise RuntimeError("Spigot or Paper did not stop cleanly")
        if reader.is_alive():
            raise RuntimeError("Incomplete server log")
        if server.returncode != 0:
            raise RuntimeError(f"Server exited {server.returncode}")
        log = log_path.read_text()
        # Inspect shutdown output too, including warnings missed by severity-only checks.
        log = re.sub(r"\x1b\[[0-9;]*m|§.", "", log)
        if scenario == "legacy":
            for expected in ("Perks for PerkTester in world", "Classic configuration: loaded",
                             "MCPerks validation: 1 perk files parsed, 0 findings."):
                if expected not in log:
                    raise RuntimeError("Missing command output: " + expected)
        error = re.search(r"[ /](?:ERROR|SEVERE)\]:\s*\[MCPerks\].*", log)
        if error:
            raise RuntimeError(error.group())
        for failure in ("Error occurred while disabling", "generated an exception", "Could not pass event",
                        "Deferred user-cache cleanup failed", "Failed to shut down", "Unable to restore perk",
                        "Unable to resolve owner for", "Partial restore of", "zip file closed"):
            if failure in log:
                raise RuntimeError(failure)


if __name__ == "__main__":
    case = sys.argv[1]
    work = ROOT / case
    fixture(work)
    if case == "protection":
        from regions import install
        install(work)
    settings = work / "plugins/MCPerks/Config.yml"
    definitions = settings.parent / "Perks"
    if case == "legacy":
        settings.write_text(legacy_resource("Config.yml").replace("LoadDefaultPerks: true", "LoadDefaultPerks: false")
                            .replace("BossBar:\n  Enabled: false", "BossBar:\n  Enabled: true"))
        old = definitions / "Classic.yml"
        old.write_text(legacy_resource("Perks/TempPermission.yml"))
        health = Path("MCPerks/src/main/resources/Perks/IncreaseMaxHealth.yml").read_text()
        (definitions / "HealthA.yml").write_text(health)
        (definitions / "HealthB.yml").write_text(health.replace("IncreaseMaxHealth:10", "IncreaseMaxHealth:4"))
        # 1.21.2 stored absolute milliseconds under the misspelled Experiaton key.
        deadline = int(time.time() * 1000) + 600_000
        (settings.parent / "ServerData.yml").write_text(
            "OfflinePerk:\n  a3fee217-77dc-343c-9975-9cf4c124f713:\n"
            f"    Classic:\n      Experiaton: {deadline}\n")
        original = old.read_bytes()
        boot(work, case)
        if f"Restored Classic until {deadline}" not in (ROOT / "legacy-legacy.log").read_text():
            raise RuntimeError("Legacy deadline changed")
        if old.read_bytes() != original or (definitions / "Fortune.yml").exists():
            raise RuntimeError("Legacy files changed or default perks installed despite opt-out")
    elif case == "multiplayer":
        settings.write_text(settings.read_text().replace("LimitActivations: false", "LimitActivations: true")
                            .replace("PerkSystemType: 'ALL'", "PerkSystemType: 'PLAYER'"))
        grant = (definitions / "LiveGrant.yml").read_text()
        (definitions / "Waiting.yml").write_text(grant.replace("live.temporary", "live.waiting"))
        boot(work, case)
    elif case in ("restart", "mysql"):
        if case == "mysql":
            settings.write_text(settings.read_text().replace("DataStorage: SQLITE", "DataStorage: MYSQL")
                                .replace("  Port: 3306", "  Port: 3306\n  UseSSL: true")
                                .replace("Host: ''", "Host: '127.0.0.1'")
                                .replace("Database: ''", "Database: 'mcperks_ci'")
                                .replace("Username: ''", "Username: 'perk_ci'")
                                .replace("Password: ''", "Password: '" + os.environ["PERK_DB_PASSWORD"] + "'"))
        config = work / "plugins/MCPerks/Config.yml"
        config.write_text(config.read_text().replace("LimitActivations: false", "LimitActivations: true"))
        perks = config.parent / "Perks"
        grant = (perks / "LiveGrant.yml").read_text()
        (perks / "LiveGrant.yml").write_text(grant.replace("TimeLasts: 1m", "TimeLasts: 15m"))
        (perks / "Waiting.yml").write_text(grant.replace("live.temporary", "live.waiting"))
        (perks / "Always.yml").write_text(grant.replace("live.temporary", "live.permanent")
                                          .replace("TimeLasts: 1m", "TimeLasts: -1"))
        for phase in ("seed", "recover", "verify"):
            boot(work, phase)
    else:
        boot(work, case)
