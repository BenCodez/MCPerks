# MCPerks

 ### Premium plugin on spigot, compile yourself and you will get no support.

## License
### Creative Commons Arttribution 3.0 Unported
https://github.com/Ben12345rocks/AdvancedCore/blob/master/VotingPlugin/LICENSE.txt

### VeinMining

Add `VeinMining` to a timed perk's `Effects` list to enable connected ore
mining for players covered by that perk in Survival.

```yaml
Effects:
  - VeinMining
VeinMining:
  MaxBlocks: 8
  MaxDistance: 4
  Materials:
    - DIAMOND_ORE
    - DEEPSLATE_DIAMOND_ORE
  Tools:
    - IRON_PICKAXE
    - DIAMOND_PICKAXE
    - NETHERITE_PICKAXE
```

The original block counts toward `MaxBlocks` (1–32, default 8).
`MaxDistance` measures block steps along the coordinate axes from the original
block (1–8, default 4). The search follows face-connected blocks of the exact
same material. Missing or empty material and tool lists allow ores (including
ancient debris) and pickaxes, respectively. The usual perk block, tool,
required enchantment and disabled-world restrictions also apply.

The held tool must be suitable for the ore and the original break must yield
a server-reported item drop before VeinMining starts. Inventory clicks, drags, drops, hand swaps and slot changes end a
pending vein. A plugin's direct same-slot replacement with an identical item
can be indistinguishable through the Bukkit inventory API.

Each extra break uses the player's main hand through the server. The batch
stops on a denied native break. Placed blocks tracked by MCPerks and unloaded
chunks are excluded. Vein breaks retain normal drop and item-damage events
and skip chaining MCPerks area mining. The effect is available on Spigot and
Paper with the native player break API and world-height API (Spigot 1.17+).
