import json
from pathlib import Path
import shutil
from urllib.parse import urlencode

from prepare import ROOT, download


def install(work):
    version = json.loads((ROOT / "version.json").read_text())["id"]
    plugins = work / "plugins"
    loaders = {"bukkit", "spigot"}
    if (ROOT / "platform").read_text() == "paper":
        loaders.add("paper")
    query = urlencode({"game_versions": json.dumps([version])})
    for project in ("worldedit", "worldguard"):
        releases = download(f"https://api.modrinth.com/v2/project/{project}/version?{query}")
        candidates = [r for r in releases if loaders.intersection(r["loaders"])]
        if not candidates:
            raise RuntimeError(f"No Bukkit {project} build for {version}")
        release = next((r for r in candidates if r["version_type"] == "release"), candidates[0])
        jar = next(f for f in release["files"] if f["primary"])
        print(project, release["version_number"], jar["hashes"]["sha512"], flush=True)
        download(jar["url"], plugins / (project + ".jar"), ("sha512", jar["hashes"]["sha512"]))

    regions = plugins / "WorldGuard/worlds/world/regions.yml"
    regions.parent.mkdir(parents=True)
    regions.write_text("""regions:
  denied:
    type: cuboid
    min: {x: 3, y: 60, z: -5}
    max: {x: 4, y: 80, z: 5}
    members: {}
    owners: {}
    priority: 10
    flags: {block-break: deny, block-place: deny, interact: deny}
""")
    config = plugins / "MCPerks/Config.yml"
    config.write_text(config.read_text().replace("Effects: []", "Effects: [VeinMining]", 1))
    for name in ("VeinMining", "AutoBlockRefill", "RightClickHarvest", "Farmer", "AutoItemPickups",
                 "TreeHarvest", "IncreaseMiningArea", "Fortune"):
        shutil.copy(Path("MCPerks/src/main/resources/Perks") / (name + ".yml"),
                    plugins / "MCPerks/Perks")
