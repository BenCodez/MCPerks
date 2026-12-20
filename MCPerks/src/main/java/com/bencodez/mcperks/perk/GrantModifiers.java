package com.bencodez.mcperks.perk;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.bukkit.Bukkit;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.attribute.AttributeModifier;
import org.bukkit.attribute.AttributeModifier.Operation;
import org.bukkit.entity.Player;
import org.bukkit.permissions.PermissionAttachment;

import com.bencodez.mcperks.MCPerksMain;
import com.bencodez.mcperks.scheduling.OwnerTasks;

/** A Perk clone represents one activation, even when the same definition is used twice. */
final class GrantModifiers {
	private record Key(Perk grant, Effect effect) {}
	private record Applied(AttributeInstance target, AttributeModifier modifier, PermissionAttachment attachment) {
		void remove() {
			if (attachment != null) attachment.remove();
			else target.removeModifier(modifier);
		}
	}

	private final Map<UUID, Map<Key, Applied>> sessions = new HashMap<>();
	private volatile boolean closed;

	static boolean manages(Effect effect) {
		return effect == Effect.TempPermission || attributeName(effect) != null;
	}

	private static String attributeName(Effect effect) {
		return switch (effect) {
		case IncreaseMaxHealth -> "MAX_HEALTH";
		case IncreaseStrength -> "ATTACK_DAMAGE";
		case IncreaseLuck -> "LUCK";
		case MoveSpeed -> "MOVEMENT_SPEED";
		default -> null;
		};
	}

	// The old key can survive logout even when the grant expired while offline.
	synchronized void reconcile(MCPerksMain plugin, Player player) {
		if (closed) return;
		for (Effect effect : Effect.values()) {
			String name = attributeName(effect);
			if (name == null) continue;
			AttributeInstance target = plugin.getVersionHandle().getPlayerAttribute(player, name);
			if (target != null) removeOrphans(plugin, target, sessions.getOrDefault(player.getUniqueId(), Map.of()));
		}
	}

	// An unclean shutdown can persist a grant key without its in-memory owner.
	private void removeOrphans(MCPerksMain plugin, AttributeInstance target, Map<Key, Applied> owned) {
		for (AttributeModifier modifier : List.copyOf(target.getModifiers())) {
			if (plugin.getVersionHandle().isAttribute(plugin, modifier)
					&& owned.values().stream().noneMatch(value -> modifier.equals(value.modifier()))) {
				target.removeModifier(modifier);
			}
		}
	}

	void dispatch(MCPerksMain plugin, Perk grant, Effect effect, List<String> players, boolean add) {
		if (closed) return;
		for (String id : List.copyOf(players)) {
			Player player = Bukkit.getPlayer(UUID.fromString(id));
			if (player == null) continue;
			OwnerTasks.run(plugin, player, () -> {
				if (add) apply(plugin, player, grant, effect);
				else release(plugin, player, grant, effect);
			}, () -> {});
		}
	}

	synchronized void apply(MCPerksMain plugin, Player player, Perk grant, Effect effect) {
		if (closed || grant.expired() || grant.modifiersSuspended(player.getUniqueId().toString())) return;
		Key key = new Key(grant, effect);
		Map<Key, Applied> owned = sessions.computeIfAbsent(player.getUniqueId(), ignored -> new HashMap<>());
		Applied existing = owned.get(key);
		if (effect == Effect.TempPermission) {
			if (existing != null || grant.temporaryPermissions().isEmpty()) return;
			PermissionAttachment attachment = player.addAttachment(plugin);
			owned.put(key, new Applied(null, null, attachment));
			for (String node : grant.temporaryPermissions()) attachment.setPermission(node, true);
			return;
		}

		String name = attributeName(effect);
		AttributeInstance target = plugin.getVersionHandle().getPlayerAttribute(player, name);
		if (target == null) return;
		if (existing != null) {
			if (!target.getModifiers().contains(existing.modifier())) target.addModifier(existing.modifier());
			owned.put(key, new Applied(target, existing.modifier(), null));
			return;
		}
		if (grant.isClearModifiers()) clearUnowned(target, owned);
		else removeOrphans(plugin, target, owned);
		Operation operation = effect == Effect.MoveSpeed ? Operation.MULTIPLY_SCALAR_1 : Operation.ADD_NUMBER;
		AttributeModifier modifier = plugin.getVersionHandle().getModifier(grant.getIncreasePercent(effect), operation);
		target.addModifier(modifier);
		owned.put(key, new Applied(target, modifier, null));
	}

	// Explicit administrative cleanup must still spare other active grants.
	private void clearUnowned(AttributeInstance target, Map<Key, Applied> owned) {
		for (AttributeModifier modifier : List.copyOf(target.getModifiers())) {
			if (owned.values().stream().noneMatch(value -> modifier.equals(value.modifier()))) {
				target.removeModifier(modifier);
			}
		}
	}

	synchronized void release(MCPerksMain plugin, Player player, Perk grant, Effect effect) {
		Map<Key, Applied> owned = sessions.get(player.getUniqueId());
		if (owned == null) return;
		Applied applied = owned.remove(new Key(grant, effect));
		if (applied == null) return;
		applied.remove();
		if (applied.target() != null && plugin.getConfigFile().getForceClearModifiers()) {
			clearUnowned(applied.target(), owned);
		}
		if (owned.isEmpty()) sessions.remove(player.getUniqueId());
	}

	synchronized void disconnect(Player player) {
		Map<Key, Applied> owned = sessions.remove(player.getUniqueId());
		if (owned != null) owned.values().forEach(Applied::remove);
	}

	synchronized void shutdown() {
		closed = true;
		sessions.values().forEach(owned -> owned.values().forEach(Applied::remove));
		sessions.clear();
	}
}
