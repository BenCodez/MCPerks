package com.bencodez.mcperks.perk;

import java.util.HashMap;
import java.util.HashSet;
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
	// A named marker distinguishes these attachments from other plugin features,
	// even if a replacement JAR has a different class loader.
	private static final class GrantPermission implements org.bukkit.permissions.PermissionRemovedExecutor {
		@Override public void attachmentRemoved(PermissionAttachment attachment) {}
	}

	private record Key(Perk grant, Effect effect) {}
	private record Applied(Player player, AttributeInstance target, AttributeModifier modifier, PermissionAttachment attachment) {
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
		Map<Key, Applied> owned = sessions.getOrDefault(player.getUniqueId(), Map.of());
		removeStalePermissions(plugin, player, owned);
		for (Effect effect : Effect.values()) {
			String name = attributeName(effect);
			if (name == null) continue;
			AttributeInstance target = plugin.getVersionHandle().getPlayerAttribute(player, name);
			if (target != null) removeOrphans(plugin, target, owned);
		}
	}

	private void removeStalePermissions(MCPerksMain plugin, Player player, Map<Key, Applied> owned) {
		// A native disable can cancel an accepted task before its first tick.
		// On the next owner reconciliation, peel off stale MCPerks attachments.
		// Removing one attachment can expose another grant for the same node.
		var seen = new HashSet<PermissionAttachment>();
		boolean removed;
		do {
			removed = false;
			for (var permission : player.getEffectivePermissions()) {
				var attachment = permission.getAttachment();
				if (attachment == null || !seen.add(attachment)) continue;
				var marker = attachment.getRemovalCallback();
				if (marker == null || !marker.getClass().getName().equals(GrantPermission.class.getName())) continue;
				var source = attachment.getPlugin();
				if (source != plugin && (source.isEnabled() || !source.getName().equals(plugin.getName()))) continue;
				if (owned.values().stream().anyMatch(a -> a.attachment() == attachment)) continue;
				removed |= attachment.remove();
			}
		} while (removed);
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
			removeStalePermissions(plugin, player, owned);
			PermissionAttachment attachment = player.addAttachment(plugin);
			attachment.setRemovalCallback(new GrantPermission());
			owned.put(key, new Applied(player, null, null, attachment));
			for (String node : grant.temporaryPermissions()) attachment.setPermission(node, true);
			return;
		}

		String name = attributeName(effect);
		AttributeInstance target = plugin.getVersionHandle().getPlayerAttribute(player, name);
		if (target == null) return;
		if (existing != null) {
			if (!target.getModifiers().contains(existing.modifier())) target.addModifier(existing.modifier());
			owned.put(key, new Applied(player, target, existing.modifier(), null));
			return;
		}
		if (grant.isClearModifiers()) clearUnowned(target, owned);
		else removeOrphans(plugin, target, owned);
		Operation operation = effect == Effect.MoveSpeed ? Operation.MULTIPLY_SCALAR_1 : Operation.ADD_NUMBER;
		AttributeModifier modifier = plugin.getVersionHandle().getModifier(grant.getIncreasePercent(effect), operation);
		target.addModifier(modifier);
		owned.put(key, new Applied(player, target, modifier, null));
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
		if (applied.attachment() != null) removeStalePermissions(plugin, player, owned);
		if (applied.target() != null && plugin.getConfigFile().getForceClearModifiers()) {
			clearUnowned(applied.target(), owned);
		}
		if (owned.isEmpty()) sessions.remove(player.getUniqueId());
	}

	synchronized void disconnect(Player player) {
		Map<Key, Applied> owned = sessions.remove(player.getUniqueId());
		if (owned != null) owned.values().forEach(Applied::remove);
	}

	void shutdown(MCPerksMain plugin) {
		Map<UUID, Player> draining = new HashMap<>();
		synchronized (this) {
			if (closed) return;
			closed = true;
			sessions.forEach((id, owned) -> {
				if (!owned.isEmpty()) draining.put(id, owned.values().iterator().next().player());
			});
		}
		// Keep handles available to quit cleanup until an owner actually runs.
		// disconnect consumes this registry's session once, even for a late callback.
		draining.forEach((id, player) -> {
			Runnable cleanup = () -> disconnect(player);
			try {
				var folia = plugin.getBukkitScheduler().getFoliaLib();
				if (!folia.isFolia() || ownsPlayer(plugin, player)) {
					cleanup.run();
					return;
				}
				// Ordinary OwnerTasks are retired immediately after the disable event.
				// Never fall back to mutating a foreign entity on the disabling thread.
				folia.getImpl().runAtEntityWithFallback(player, task -> cleanup.run(), () -> {})
						.whenComplete((result, error) -> {
							if (error != null || result != com.bencodez.simpleapi.folialib.enums.EntityTaskResult.SUCCESS) {
								plugin.getLogger().warning("Modifier cleanup unavailable for " + id + ": " + result);
							}
						});
			} catch (RuntimeException failure) {
				plugin.getLogger().log(java.util.logging.Level.WARNING, "Unable to remove modifiers for " + id, failure);
			}
		});
	}

	// Spigot has no region ownership API. An unknown Folia context is never assumed safe.
	private static boolean ownsPlayer(MCPerksMain plugin, Player player) {
		try {
			return Boolean.TRUE.equals(org.bukkit.Server.class
					.getMethod("isOwnedByCurrentRegion", org.bukkit.entity.Entity.class)
					.invoke(plugin.getServer(), player));
		} catch (ReflectiveOperationException unavailable) {
			return false;
		}
	}
}
