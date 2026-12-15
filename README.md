# MCPerks

 ### Premium plugin on spigot, compile yourself and you will get no support.

## PrecisionMode

Add this optional section to `Config.yml` and reload MCPerks to let players skip
selected perk effects while breaking blocks:

```yaml
PrecisionMode:
  Condition: SNEAKING
  Effects:
    - TreeHarvest
    - AutoPlant
```

Use `SNEAKING` to suppress the selected effects while the player is sneaking,
or `NOT_SNEAKING` to suppress them while the player is standing normally.
Supported effects are `TreeHarvest`, `AutoPlant`, `Fortune`, `Farmer` and
`IncreaseMiningArea`. Condition and effect names are case-insensitive. An
unknown or missing condition disables suppression. Unknown effect names are
ignored, and an omitted or empty list leaves all effects available.

This server-wide setting uses the player's sneak state at the start of each
uncancelled block break handled by MCPerks. Perk eligibility, scope, disabled
worlds and timers continue to apply. Suppression skips starting the selected
effect for that break, including any cancellation normally performed by that
effect. Work already scheduled by an earlier break still runs. The setting
does not change vanilla enchantments or save any player state.

## License
### Creative Commons Arttribution 3.0 Unported
https://github.com/Ben12345rocks/AdvancedCore/blob/master/VotingPlugin/LICENSE.txt
