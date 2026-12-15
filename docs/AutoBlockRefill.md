# AutoBlockRefill

Add `AutoBlockRefill` to a perk's `Effects` list to refill a survival player's placement hand after its last item is placed:

```yaml
Enabled: true
TimeLasts: 60
Effects:
- AutoBlockRefill
```

The effect supports the selected hotbar slot and off-hand. It moves a whole matching stack from the 36 storage slots, preserving metadata, enchantments and custom item data. Armor slots are not sources. Items with different metadata do not match.

Refill runs on the next owner tick, after normal placement consumption. It skips cancelled or denied placements and stops if the hand is occupied, the selected slot or inventory changes, the source stack changes, the player reconnects or changes worlds, the perk expires/is removed, or configuration reloads. It does not create items or consume perk charges.

The current enabled perk definition must still include the effect after a reload; existing grants retain their original deadline. Existing disabled worlds, affected-player membership and permission-scoped perk permissions apply. `WhitelistedBlocks`/`BlacklistedBlocks` filter the placed block; `WhitelistedTools` and `RequiredEnchants`, when configured, filter the placed item. Enchantment requirements follow existing exact-level matching. An invalid enchantment key prevents the effect.

No new configuration is required for existing perks; without this effect they retain their behavior. Existing perk durations and storage formats are unchanged.
