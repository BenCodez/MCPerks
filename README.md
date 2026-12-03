# MCPerks

 ### Premium plugin on spigot, compile yourself and you will get no support.

## Right-click harvest

Add `RightClickHarvest` to a perk's `Effects` list to let survival players harvest mature
wheat, carrots, potatoes, beetroot, and nether wart by right-clicking with their
main hand. For example, add the following settings to an existing perk:

```yaml
Effects:
- 'RightClickHarvest'
WhitelistedTools:
- 'IRON_HOE'
DisabledWorlds:
- 'protected_world'
```

The perk uses the same tool, block, and enchantment restrictions as AutoPlant
and needs one plain planting item in the player's main inventory. The server handles
the harvest and normal drops with the held tool. Farmer can still add its crop
bonus. Right-click harvesting processes one crop at a time. When placement
protection denies replanting and the crop can be rolled back, the player keeps
the planting item. Servers without the Bukkit player-break and
placement-validation APIs leave this effect inactive.

## License
### Creative Commons Arttribution 3.0 Unported
https://github.com/Ben12345rocks/AdvancedCore/blob/master/VotingPlugin/LICENSE.txt
