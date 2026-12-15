# MCPerks

 ### Premium plugin on spigot, compile yourself and you will get no support.

## License
### Creative Commons Arttribution 3.0 Unported
https://github.com/Ben12345rocks/AdvancedCore/blob/master/VotingPlugin/LICENSE.txt

### Perk diagnostics

Operators and users with `MCPerks.Admin.Diagnose` can run
`/mcperksdiagnose Alex` to see the configured perks and Alex's current grants,
or `/mcperksdiagnose Alex Miner` to compare a loaded definition with each
matching live grant. The player must be online. Expiry is the grant's scheduled
deadline in UTC. A grant can remain listed briefly after its deadline while
normal deactivation runs.

The detailed view shows the current world, permissions, recorded recipients,
and configured tool, block, and enchantment restrictions. Restrictions apply
according to the effect. The listener recipient/world check can pass because
of another perk that grants the same effect. Event cancellation, protection
plugins, and event-specific inputs are evaluated during gameplay. The command
does not simulate an event or modify player or perk data.
