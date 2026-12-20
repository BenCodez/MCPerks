"""Boot one disposable, loopback-only server per scenario, always tear down."""
from concurrent.futures import ThreadPoolExecutor
from pathlib import Path
import queue
import re
import shutil
import subprocess
import sys
import threading
import time

from client import play
from prepare import ROOT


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
    # OfflinePlayer:PerkTester is the only whitelisted identity, never an operator.
    (directory / "whitelist.json").write_text(
        '[{"uuid":"a3fee217-77dc-343c-9975-9cf4c124f713","name":"PerkTester"}]')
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
    # Match VotingPlugin's live Spigot launcher, including the runner's native CPU count.
    options = ["-Xms512M", "-Xmx2G"] if spigot else ["-Xmx3G", "-XX:ActiveProcessorCount=2"]
    command = ["java", *options, "-Dlive.scenario=" + scenario, "-jar", str(ROOT / "server.jar")]
    if spigot:
        command.append("--nojline")
    command.append("nogui")
    lines = queue.Queue()
    controls = queue.Queue()
    interact = None
    with subprocess.Popen(command, cwd=directory, stdin=subprocess.PIPE, stdout=subprocess.PIPE,
                          stderr=subprocess.STDOUT, text=True, errors="replace") as server:
        def capture():
            with (ROOT / (scenario + ".log")).open("w") as log:
                for line in server.stdout:
                    log.write(line)
                    print(line, end="", flush=True)
                    lines.put(line)
                lines.put(None)

        reader = threading.Thread(target=capture, daemon=True)
        reader.start()
        pool = ThreadPoolExecutor(max_workers=1)
        client = None
        deadline = time.monotonic() + 300
        passed = False
        try:
            while time.monotonic() < deadline:
                if client and client.done():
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
                if client is None and "Done (" in line and "For help" in line:
                    client = pool.submit(play, ROOT, controls)
                    deadline = time.monotonic() + 75
                if client and "[LiveProbe] PROBE_ACTION " in line:
                    interact = interact or controls.get(timeout=5)
                    interact(line.split("PROBE_ACTION ", 1)[1].strip())
                if client and "[LiveProbe] PROBE_PASSED " + scenario in line:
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
        log = (ROOT / (scenario + ".log")).read_text()
        # Inspect shutdown output too, including warnings missed by severity-only checks.
        log = re.sub(r"\x1b\[[0-9;]*m|§.", "", log)
        error = re.search(r"[ /](?:ERROR|SEVERE)\]:\s*\[MCPerks\].*", log)
        if error:
            raise RuntimeError(error.group())
        for failure in ("Error occurred while disabling", "generated an exception", "Could not pass event",
                        "Deferred user-cache cleanup failed", "Failed to shut down", "Unable to restore perk",
                        "Unable to resolve owner for", "zip file closed"):
            if failure in log:
                raise RuntimeError(failure)


if __name__ == "__main__":
    case = sys.argv[1]
    work = ROOT / case
    fixture(work)
    if case == "protection":
        from regions import install
        install(work)
    if case == "restart":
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
