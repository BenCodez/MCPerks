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

import com.bencodez.mcperks.MCPerksMain;
import com.bencodez.mcperks.perk.Effect;
import com.bencodez.mcperks.perk.Perk;
import com.bencodez.mcperks.perk.PerkHandler;
import com.bencodez.mcperks.perk.PerkSystemType;

public final class PerkDiagnostics implements CommandExecutor {
	private static final String PERMISSION = "MCPerks.Admin.Diagnose";

	private final MCPerksMain plugin;

	public PerkDiagnostics(MCPerksMain plugin) {
		this.plugin = plugin;
	}

	@Override
	public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
		if (!sender.hasPermission(PERMISSION)) {
			sender.sendMessage("Permission denied.");
			return true;
		}
		if (args.length < 1 || args.length > 2) {
			return false;
		}
		Player player = plugin.getServer().getPlayerExact(args[0]);
		if (player == null || !player.isOnline()) {
			sender.sendMessage("Player must be online.");
			return true;
		}
		inspect(sender, player, args.length == 2 ? args[1] : null);
		return true;
	}

	private void inspect(CommandSender sender, Player player, String perkName) {
		PerkHandler handler = plugin.getPerkHandler();
		Map<String, String> configured = new TreeMap<>();
		configured.putAll(handler.getUnloadedPerks());
		handler.getLoadedPerks().forEach((name, perk) -> configured.put(name, "loaded"));
		List<Perk> grants = new ArrayList<>(handler.getActivePerks());
		String uuid = player.getUniqueId().toString();
		String world = player.getWorld().getName();
		sender.sendMessage("Perks for " + player.getName() + " in " + world);

		if (perkName == null) {
			sender.sendMessage("Configured perks: " + configured);
			sender.sendMessage("Active grants for player: " + grants.stream()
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
				sender.sendMessage("Enter an exact perk name. Matching names: " + candidates);
				return;
			}
			exactName = candidates.isEmpty() ? perkName : candidates.getFirst();
		}

		Perk definition = handler.getLoadedPerks().get(exactName);
		List<Perk> matching = grants.stream().filter(grant -> grant.getPerk().equals(exactName)).toList();
		sender.sendMessage(exactName + " configuration: " + configured.getOrDefault(exactName, "no definition found"));
		if (definition != null) {
			String activationPermission = "MCPerks." + definition.getPerk();
			if (!player.hasPermission(activationPermission) && !player.hasPermission("MCPerks.AllPerks")) {
				sender.sendMessage("Missing self-activation permission: " + activationPermission + " or MCPerks.AllPerks");
			}
			describe(sender, "Configured definition", definition, world);
		}

		boolean permissionScope = (definition != null && definition.getPerkType() == PerkSystemType.PERMISSION)
				|| matching.stream().anyMatch(grant -> grant.getPerkType() == PerkSystemType.PERMISSION);
		if (permissionScope) {
			String audiencePermission = PerkSystemType.PERMISSION.getPermissionRequired();
			if (!audiencePermission.isBlank() && !player.hasPermission(audiencePermission)) {
				sender.sendMessage("Missing current shared PERMISSION-scope permission: " + audiencePermission);
			}
		}

		if (matching.isEmpty()) {
			sender.sendMessage("No active grant for this perk.");
		}
		long now = System.currentTimeMillis();
		for (Perk grant : matching) {
			boolean included = grant.getEffectedPlayers().contains(uuid);
			sender.sendMessage("Active " + grant.getPerkType() + " grant, " + expiry(grant, now)
					+ ", " + (included ? "player in recipient list" : "player outside recipient list"));
			describe(sender, "Active grant", grant, world);
		}

		Set<Effect> effects = new LinkedHashSet<>();
		if (definition != null) {
			effects.addAll(definition.getEffects());
		}
		matching.forEach(grant -> effects.addAll(grant.getEffects()));
		for (Effect effect : effects) {
			if (grants.stream().anyMatch(grant -> grant.hasEffect(effect)
					&& grant.getEffectedPlayers().contains(uuid) && hasInvalidWorlds(grant))) {
				sender.sendMessage(effect + " listener recipient/world check unavailable due to invalid DisabledWorlds.");
				continue;
			}
			boolean eligible = handler.effectActive(effect, uuid, world);
			sender.sendMessage(effect + " passes listener recipient/world check (any grant): " + eligible);
			if (eligible && effect == Effect.Fly && !plugin.getEffectHandler().getFlyWorlds(uuid).contains(world)) {
				sender.sendMessage("Fly world-change listener rejects this world under the selected grant's FlyWorlds.");
			}
		}
	}

	private static void describe(CommandSender sender, String source, Perk perk, String world) {
		if (perk.isInvalidDisabledWorldsOverride()) {
			sender.sendMessage(source + " invalid DisabledWorlds override: expected a list. Using global defaults.");
		}
		String worldStatus = hasInvalidWorlds(perk) ? " (invalid configuration: expected world names)"
				: perk.isNotInDisabledWorld(world) ? "" : " (current world disabled)";
		sender.sendMessage(source + " effects: " + perk.getEffects() + " | Disabled worlds: "
				+ perk.getDisabledWorlds() + worldStatus);
		if (perk.hasEffect(Effect.TreeHarvest) || perk.hasEffect(Effect.AutoPlant)
				|| perk.hasEffect(Effect.IncreaseMiningArea)) {
			sender.sendMessage(source + " mining, tree harvest, and auto-plant restrictions | Tools: " + perk.getWhitelistedTools()
					+ " | Allowed blocks: " + perk.getWhitelistedBlocks()
					+ " | Denied blocks: " + perk.getBlacklistedBlocks()
					+ " | Required enchantments: " + perk.getRequiredEnchants());
		}
		if (perk.hasEffect(Effect.Fortune)) {
			sender.sendMessage(source + " Fortune blocks: " + perk.getBlocks());
		}
		if (perk.hasEffect(Effect.Fly)) {
			sender.sendMessage(source + " Fly worlds: " + perk.getFlyWorlds());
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
