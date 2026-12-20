package com.bencodez.mcperks.commands;

import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;

import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;

import com.bencodez.advancedcore.api.command.CommandHandler;
import com.bencodez.mcperks.MCPerksMain;
import com.bencodez.mcperks.perk.Effect;
import com.bencodez.mcperks.perk.Perk;
import com.bencodez.mcperks.perk.PerkHandler;
import com.bencodez.mcperks.perk.PerkSystemType;
import com.bencodez.mcperks.scheduling.OwnerTasks;

public final class PerkDiagnostics implements CommandExecutor {
	private static final String PERMISSION = "MCPerks.Admin.Diagnose";

	private final MCPerksMain plugin;

	public PerkDiagnostics(MCPerksMain plugin) {
		this.plugin = plugin;
	}

	public static void register(MCPerksMain main) {
		var diagnostics = new PerkDiagnostics(main);
		for (String[] syntax : List.of(new String[] {"Diagnose", "(player)"},
				new String[] {"Diagnose", "(player)", "(perk)"})) {
			main.getCommands().add(new CommandHandler(main, syntax, PERMISSION, "Inspect player perks without making changes") {
				@Override
				public boolean runCommand(CommandSender sender, String[] args) {
					// SimpleAPI normally expands partial player names before checking permission
					// and dispatches asynchronously. Keep exact-session lookup and owner dispatch.
					if (args.length != syntax.length || !syntax[0].equalsIgnoreCase(args[0])) return false;
					execute(sender, args);
					return true;
				}

				@Override
				public void execute(CommandSender sender, String[] args) {
					diagnostics.diagnose(sender, args[1], args.length == 3 ? args[2] : null);
				}
			});
		}
	}

	@Override
	public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
		if (args.length < 1 || args.length > 2) return false;
		return diagnose(sender, args[0], args.length == 2 ? args[1] : null);
	}

	private boolean diagnose(CommandSender sender, String target, String perkName) {
		if (!sender.hasPermission(PERMISSION)) {
			sender.sendMessage("Permission denied.");
			return true;
		}
		Player player = plugin.getServer().getPlayerExact(target);
		if (player == null) {
			sender.sendMessage("Player must be online.");
			return true;
		}
		Runnable offline = () -> reply(sender, List.of("Player must be online."));
		OwnerTasks.run(plugin, player, () -> {
			if (!player.isOnline() || plugin.getServer().getPlayerExact(target) != player) {
				offline.run();
				return;
			}
			List<String> lines = new ArrayList<>();
			inspect(lines, player, perkName);
			reply(sender, lines);
		}, offline);
		return true;
	}

	private void reply(CommandSender sender, List<String> lines) {
		if (!plugin.isEnabled()) return;
		if (sender instanceof Player admin) {
			OwnerTasks.run(plugin, admin, () -> {
				if (admin.isOnline() && plugin.getServer().getPlayer(admin.getUniqueId()) == admin
						&& admin.hasPermission(PERMISSION)) {
					lines.forEach(admin::sendMessage);
				}
			}, () -> {});
		} else {
			lines.forEach(sender::sendMessage);
		}
	}

	private void inspect(List<String> lines, Player player, String perkName) {
		PerkHandler handler = plugin.getPerkHandler();
		Map<String, String> configured = new TreeMap<>();
		configured.putAll(handler.getUnloadedPerks());
		handler.getLoadedPerks().forEach((name, perk) -> configured.put(name, "loaded"));
		List<Perk> grants = new ArrayList<>(handler.getActivePerks());
		String uuid = player.getUniqueId().toString();
		String world = player.getWorld().getName();
		lines.add("Perks for " + player.getName() + " in " + world);

		if (perkName == null) {
			lines.add("Configured perks: " + configured);
			lines.add("Active grants for player: " + grants.stream()
					.filter(perk -> perk.getEffectedPlayers().contains(uuid))
					.map(perk -> perk.getPerk() + " (" + expiry(perk, System.currentTimeMillis()) + ")")
					.toList());
			return;
		}

		Set<String> names = new LinkedHashSet<>(configured.keySet());
		grants.forEach(grant -> names.add(grant.getPerk()));
		String exactName;
		if (names.contains(perkName)) {
			exactName = perkName;
		} else {
			List<String> candidates = names.stream().filter(perkName::equalsIgnoreCase).toList();
			if (candidates.size() > 1) {
				lines.add("Enter an exact perk name. Matching names: " + candidates);
				return;
			}
			exactName = candidates.isEmpty() ? perkName : candidates.getFirst();
		}

		Perk definition = handler.getLoadedPerks().get(exactName);
		List<Perk> matching = grants.stream().filter(grant -> grant.getPerk().equals(exactName)).toList();
		lines.add(exactName + " configuration: " + configured.getOrDefault(exactName, "no definition found"));
		if (definition != null) {
			String activationPermission = "MCPerks." + definition.getPerk();
			if (!player.hasPermission(activationPermission) && !player.hasPermission("MCPerks.AllPerks")) {
				lines.add("Missing self-activation permission: " + activationPermission + " or MCPerks.AllPerks");
			}
			describe(lines, "Configured definition", definition, world);
		}

		Set<String> permissions = new LinkedHashSet<>();
		if (definition != null && definition.getPerkType() == PerkSystemType.PERMISSION) {
			permissions.add(definition.getAudiencePermission());
		}
		for (Perk grant : matching) {
			if (grant.getPerkType() == PerkSystemType.PERMISSION) {
				permissions.add(grant.getAudiencePermission());
			}
		}
		for (String permission : permissions) {
			if (!player.hasPermission(permission)) {
				lines.add("Missing PERMISSION-scope permission: " + permission);
			}
		}

		if (matching.isEmpty()) {
			lines.add("No active grant for this perk.");
		}
		long now = System.currentTimeMillis();
		for (Perk grant : matching) {
			boolean included = grant.getEffectedPlayers().contains(uuid);
			lines.add("Active " + grant.getPerkType() + " grant, " + expiry(grant, now)
					+ ", " + (included ? "player in recipient list" : "player outside recipient list"));
			describe(lines, "Active grant", grant, world);
		}

		Set<Effect> effects = new LinkedHashSet<>();
		if (definition != null) {
			effects.addAll(definition.getEffects());
		}
		matching.forEach(grant -> effects.addAll(grant.getEffects()));
		for (Effect effect : effects) {
			if (grants.stream().anyMatch(grant -> grant.hasEffect(effect)
					&& grant.getEffectedPlayers().contains(uuid) && hasInvalidWorlds(grant))) {
				lines.add(effect + " listener recipient/world check unavailable due to invalid DisabledWorlds.");
				continue;
			}
			boolean eligible = handler.effectActive(effect, uuid, world);
			lines.add(effect + " passes listener recipient/world check (any grant): " + eligible);
			if (eligible && effect == Effect.Fly && !plugin.getEffectHandler().getFlyWorlds(uuid).contains(world)) {
				lines.add("Fly world-change listener rejects this world under the selected grant's FlyWorlds.");
			}
		}
	}

	private static void describe(List<String> lines, String source, Perk perk, String world) {
		if (perk.isInvalidDisabledWorldsOverride()) {
			lines.add(source + " invalid DisabledWorlds override: expected a list. Using global defaults.");
		}
		String worldStatus = hasInvalidWorlds(perk) ? " (invalid configuration: expected world names)"
				: perk.isNotInDisabledWorld(world) ? "" : " (current world disabled)";
		lines.add(source + " effects: " + perk.getEffects() + " | Disabled worlds: "
				+ perk.getDisabledWorlds() + worldStatus);
		if (perk.hasEffect(Effect.TreeHarvest) || perk.hasEffect(Effect.AutoPlant)
				|| perk.hasEffect(Effect.IncreaseMiningArea)) {
			lines.add(source + " mining, tree harvest, and auto-plant restrictions | Tools: " + perk.getWhitelistedTools()
					+ " | Allowed blocks: " + perk.getWhitelistedBlocks()
					+ " | Denied blocks: " + perk.getBlacklistedBlocks()
					+ " | Required enchantments: " + perk.getRequiredEnchants());
		}
		if (perk.hasEffect(Effect.Fortune)) {
			lines.add(source + " Fortune blocks: " + perk.getBlocks());
		}
		if (perk.hasEffect(Effect.Fly)) {
			lines.add(source + " Fly worlds: " + perk.getFlyWorlds());
		}
	}

	private static boolean hasInvalidWorlds(Perk perk) {
		List<?> worlds = perk.getDisabledWorlds();
		return worlds.stream().anyMatch(world -> !(world instanceof String));
	}

	private static String expiry(Perk grant, long now) {
		long expiry = grant.getScheduledExpiry();
		if (expiry == -1) {
			return "no expiry";
		}
		if (expiry <= 0) {
			return "expiry unavailable";
		}
		return (expiry <= now ? "expiry passed " : "expires ") + Instant.ofEpochMilli(expiry);
	}
}
