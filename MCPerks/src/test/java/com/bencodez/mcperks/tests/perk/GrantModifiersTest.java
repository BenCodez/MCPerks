package com.bencodez.mcperks.tests.perk;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import org.bukkit.attribute.AttributeInstance;
import org.bukkit.attribute.AttributeModifier;
import org.bukkit.attribute.AttributeModifier.Operation;
import org.bukkit.entity.Player;
import org.bukkit.permissions.PermissionAttachment;
import org.junit.jupiter.api.Test;

import com.bencodez.mcperks.perk.Effect;
import com.bencodez.mcperks.perk.Perk;
import com.bencodez.mcperks.MCPerksMain;
import com.bencodez.mcperks.configs.Config;
import com.bencodez.mcperks.configs.ConfigPerks;
import com.bencodez.mcperks.version.VersionHandle;

class GrantModifiersTest {
	@Test
	void loadingAndReloadingAnotherDefinitionDoesNotChangeExistingGrants() throws Exception {
		try (var config = mockStatic(ConfigPerks.class)) {
			ConfigPerks data = mock(ConfigPerks.class);
			config.when(ConfigPerks::getInstance).thenReturn(data);
			when(data.getPerkDescription(anyString())).thenReturn("");
			when(data.getPerkPercentIncrease(anyString())).thenReturn(75.0);
			when(data.getPerkEffects("small")).thenReturn(new ArrayList<>(List.of(
					"Fortune:50", "Farmer", "TempPermission:a|b", "TempPermission:example.use")));
			Perk definition = new Perk("small");
			Perk small = definition.clone();
			when(data.getPerkEffects("large")).thenReturn(new ArrayList<>(List.of("Fortune:200", "TempPermission:c")));
			Perk large = new Perk("large").clone();
			when(data.getPerkEffects("small")).thenReturn(new ArrayList<>(List.of("Fortune:90")));
			assertEquals(90, new Perk("small").getIncreasePercent(Effect.Fortune));
			definition.getEffects().clear();
			assertTrue(small.hasEffect(Effect.Fortune));
			String id = UUID.randomUUID().toString();
			small.getEffectedPlayers().add(id);
			small.setModifiersSuspended(id, true);
			assertFalse(small.getEffectedPlayers().contains(id));
			assertTrue(small.modifiersSuspended(id));
			small.setModifiersSuspended(id, false);
			assertEquals(List.of(id), small.getEffectedPlayers());
			assertEquals(50, small.getIncreasePercent(Effect.Fortune));
			assertEquals(75, small.getIncreasePercent(Effect.Farmer));
			assertEquals(200, large.getIncreasePercent(Effect.Fortune));
			assertEquals(Set.of("a", "b", "example.use"), nodes(small));
			assertEquals(Set.of("c"), nodes(large));
			when(data.getPerkEffects("typo")).thenReturn(new ArrayList<>(List.of("Fortun:50")));
			assertThrows(IllegalArgumentException.class, () -> new Perk("typo"));
			assertTrue(new Perk("empty").getEffects().isEmpty());
		}
	}

	@Test
	void restoredRecipientsWaitForEligibilityAndExcludeNewPlayers() throws Exception {
		try (var config = mockStatic(ConfigPerks.class)) {
			ConfigPerks data = mock(ConfigPerks.class);
			config.when(ConfigPerks::getInstance).thenReturn(data);
			when(data.getPerkDescription(anyString())).thenReturn("");
			when(data.getPerkType("test")).thenReturn(com.bencodez.mcperks.perk.PerkSystemType.ALL);
			Perk grant = new Perk("test").clone();
			String offline = UUID.randomUUID().toString();
			String online = UUID.randomUUID().toString();
			String late = UUID.randomUUID().toString();
			grant.getEffectedPlayers().addAll(List.of(online, late));
			var restore = Perk.class.getDeclaredMethod("restoreRecipients", List.class);
			restore.setAccessible(true);
			restore.invoke(grant, List.of(offline, online, "invalid"));
			assertEquals(List.of(online, late), grant.getEffectedPlayers());
			assertFalse(grant.receivedActivation(late));
			assertTrue(grant.modifiersSuspended(offline));
			assertEquals(Set.of(offline, online), Set.copyOf(grant.restartRecipients()));
			grant.setModifiersSuspended(offline, false);
			assertEquals(List.of(online, late, offline), grant.getEffectedPlayers());
			when(data.getPerkType("town")).thenReturn(com.bencodez.mcperks.perk.PerkSystemType.TOWNY);
			Perk town = new Perk("town").clone();
			town.getEffectedPlayers().add(online);
			restore.invoke(town, List.of(online, offline));
			assertEquals(List.of(online), town.restartRecipients());
			assertFalse(town.modifiersSuspended(offline));
		}
	}

	@Test
	void bareEffectsInheritOnlyTheirOwnDefinitionsFirstPercentage() {
		try (var config = mockStatic(ConfigPerks.class)) {
			ConfigPerks data = mock(ConfigPerks.class);
			config.when(ConfigPerks::getInstance).thenReturn(data);
			when(data.getPerkDescription(anyString())).thenReturn("");
			when(data.getPerkPercentIncrease(anyString())).thenReturn(-1.0);
			when(data.getPerkEffects("legacy")).thenReturn(new ArrayList<>(List.of(
					"Fortune:100", "DoubleExperience:200", "Farmer")));
			when(data.getPerkEffects("other")).thenReturn(new ArrayList<>(List.of("Fortune:50", "Farmer")));
			Perk legacy = new Perk("legacy").clone();
			assertEquals(50, new Perk("other").getIncreasePercent(Effect.Farmer));
			assertEquals(100, legacy.getIncreasePercent(Effect.Farmer));
			assertEquals(200, legacy.getIncreasePercent(Effect.DoubleExperience));
		}
	}

	@Test
	void overlappingNodesHaveIndependentLifetimes() throws Exception {
		var grants = new Registry();
		MCPerksMain plugin = mock(MCPerksMain.class);
		Player player = mock(Player.class);
		when(player.getUniqueId()).thenReturn(UUID.randomUUID());
		PermissionAttachment first = mock(PermissionAttachment.class);
		PermissionAttachment second = mock(PermissionAttachment.class);
		when(player.addAttachment(plugin)).thenReturn(first, second);
		Perk a = mock(Perk.class), b = mock(Perk.class);
		when(nodes(a)).thenReturn(Set.of("shared", "a"));
		when(nodes(b)).thenReturn(Set.of("shared", "b"));
		grants.change("apply", plugin, player, a, Effect.TempPermission);
		grants.change("apply", plugin, player, a, Effect.TempPermission);
		grants.change("apply", plugin, player, b, Effect.TempPermission);
		verify(player, times(2)).addAttachment(plugin);
		verify(first).setPermission("shared", true);
		verify(second).setPermission("shared", true);
		verify(second, never()).setPermission("a", true);
		grants.change("release", plugin, player, a, Effect.TempPermission);
		grants.change("release", plugin, player, a, Effect.TempPermission);
		verify(first).remove();
		verify(second, never()).remove();
		grants.disconnect(player);
		verify(second).remove();
		when(b.modifiersSuspended(player.getUniqueId().toString())).thenReturn(true);
		grants.change("apply", plugin, player, b, Effect.TempPermission);
		verify(player, times(2)).addAttachment(plugin);
	}

	@Test
	void releasingOneGrantLeavesTheOtherAndForeignModifiersAlone() throws Exception {
		MCPerksMain plugin = mock(MCPerksMain.class);
		var grants = new Registry();
		Config config = mock(Config.class);
		when(plugin.getConfigFile()).thenReturn(config);
		VersionHandle version = mock(VersionHandle.class);
		when(plugin.getVersionHandle()).thenReturn(version);
		Player player = mock(Player.class);
		when(player.getUniqueId()).thenReturn(UUID.randomUUID());
		AttributeInstance target = mock(AttributeInstance.class);
		when(version.getPlayerAttribute(player, "LUCK")).thenReturn(target);
		AttributeModifier first = mock(AttributeModifier.class), second = mock(AttributeModifier.class);
		AttributeModifier foreign = mock(AttributeModifier.class);
		AttributeModifier legacy = mock(AttributeModifier.class);
		when(target.getModifiers()).thenReturn(List.of(legacy, foreign), List.of(first, foreign));
		when(version.isAttribute(plugin, legacy)).thenReturn(true);
		when(version.isAttribute(plugin, first)).thenReturn(true);
		when(version.isAttribute(plugin, second)).thenReturn(true);
		when(version.getModifier(2, Operation.ADD_NUMBER)).thenReturn(first);
		when(version.getModifier(5, Operation.ADD_NUMBER)).thenReturn(second);
		Perk a = mock(Perk.class), b = mock(Perk.class);
		when(a.getIncreasePercent(Effect.IncreaseLuck)).thenReturn(2.0);
		when(b.getIncreasePercent(Effect.IncreaseLuck)).thenReturn(5.0);
		grants.change("apply", plugin, player, a, Effect.IncreaseLuck);
		grants.change("apply", plugin, player, b, Effect.IncreaseLuck);
		AttributeModifier orphan = mock(AttributeModifier.class);
		when(version.isAttribute(plugin, orphan)).thenReturn(true);
		when(target.getModifiers()).thenReturn(List.of(first, second, foreign, orphan));
		grants.reconcile(plugin, player);
		verify(target).removeModifier(orphan);
		verify(target, never()).removeModifier(first);
		verify(target, never()).removeModifier(second);
		grants.change("apply", plugin, player, b, Effect.IncreaseLuck);
		var order = inOrder(target);
		order.verify(target).removeModifier(legacy);
		order.verify(target).addModifier(first);
		verify(target).addModifier(second);
		grants.change("release", plugin, player, a, Effect.IncreaseLuck);
		verify(target).removeModifier(first);
		verify(target, never()).removeModifier(second);
		new com.bencodez.mcperks.tests.scheduling.OwnerTaskHarness(plugin, player);
		grants.shutdown(plugin);
		verify(target).removeModifier(second);
		verify(target, never()).removeModifier(foreign);
	}

	@Test
	void foliaDisableDrainsEachPlayerOnlyOnTheirOwnScheduler() throws Exception {
		MCPerksMain plugin = mock(MCPerksMain.class);
		when(plugin.isEnabled()).thenReturn(true);
		when(plugin.getLogger()).thenReturn(mock(java.util.logging.Logger.class));
		Player player = mock(Player.class), retired = mock(Player.class);
		when(player.getUniqueId()).thenReturn(UUID.randomUUID());
		when(retired.getUniqueId()).thenReturn(UUID.randomUUID());
		var harness = new com.bencodez.mcperks.tests.scheduling.OwnerTaskHarness(plugin, player, true);
		when(harness.implementation.runAtEntityWithFallback(eq(retired), any(), any()))
				.thenReturn(java.util.concurrent.CompletableFuture.completedFuture(
						com.bencodez.simpleapi.folialib.enums.EntityTaskResult.SCHEDULER_RETIRED));
		var handler = new com.bencodez.mcperks.perk.EffectHandler(plugin);
		when(plugin.getEffectHandler()).thenReturn(handler);
		var field = handler.getClass().getDeclaredField("grants");
		field.setAccessible(true);
		var grants = new Registry(field.get(handler));
		Perk grant = mock(Perk.class);
		when(nodes(grant)).thenReturn(Set.of("temporary"));
		PermissionAttachment first = mock(PermissionAttachment.class), second = mock(PermissionAttachment.class);
		when(player.addAttachment(plugin)).thenReturn(first);
		when(retired.addAttachment(plugin)).thenReturn(second);
		VersionHandle version = mock(VersionHandle.class);
		when(plugin.getVersionHandle()).thenReturn(version);
		AttributeInstance target = mock(AttributeInstance.class);
		AttributeModifier modifier = mock(AttributeModifier.class);
		when(version.getPlayerAttribute(player, "LUCK")).thenReturn(target);
		when(version.getModifier(0, Operation.ADD_NUMBER)).thenReturn(modifier);
		grants.change("apply", plugin, player, grant, Effect.TempPermission);
		grants.change("apply", plugin, player, grant, Effect.IncreaseLuck);
		grants.change("apply", plugin, retired, grant, Effect.TempPermission);
		harness.lifecycle.fireDisable(plugin);
		assertEquals(1, harness.tasks.size());
		handler.shutdownModifiers();
		verify(first, never()).remove();
		verify(second, never()).remove();
		verify(target, never()).removeModifier(modifier);
		harness.tasks.remove().run();
		verify(first).remove();
		verify(target).removeModifier(modifier);
		verify(second, never()).remove();
		verify(plugin.getLogger()).warning(contains("Modifier cleanup unavailable"));
		grants.disconnect(retired);
		verify(second).remove();
		grants.change("apply", plugin, player, grant, Effect.TempPermission);
		verify(player).addAttachment(plugin);
		assertTrue(harness.tasks.isEmpty());
	}

	@Test
	void cancelledNativeTaskLeavesRecoverablePermissionsOnReenable() throws Exception {
		MCPerksMain plugin = mock(MCPerksMain.class);
		when(plugin.isEnabled()).thenReturn(true);
		Player player = mock(Player.class);
		when(player.getUniqueId()).thenReturn(UUID.randomUUID());
		var harness = new com.bencodez.mcperks.tests.scheduling.OwnerTaskHarness(plugin, player, true);
		var handler = new com.bencodez.mcperks.perk.EffectHandler(plugin);
		when(plugin.getEffectHandler()).thenReturn(handler);
		var field = handler.getClass().getDeclaredField("grants");
		field.setAccessible(true);
		var grants = new Registry(field.get(handler));
		Perk grant = mock(Perk.class);
		when(nodes(grant)).thenReturn(Set.of("temporary"));
		PermissionAttachment attachment = mock(PermissionAttachment.class);
		when(player.addAttachment(plugin)).thenReturn(attachment);
		when(attachment.getPlugin()).thenReturn(plugin);
		grants.change("apply", plugin, player, grant, Effect.TempPermission);
		var marker = org.mockito.ArgumentCaptor.forClass(org.bukkit.permissions.PermissionRemovedExecutor.class);
		verify(attachment).setRemovalCallback(marker.capture());
		when(attachment.getRemovalCallback()).thenReturn(marker.getValue());
		var info = mock(org.bukkit.permissions.PermissionAttachmentInfo.class);
		when(info.getAttachment()).thenReturn(attachment);
		when(player.getEffectivePermissions()).thenReturn(Set.of(info));
		when(plugin.getVersionHandle()).thenReturn(mock(VersionHandle.class));
		grants.reconcile(plugin, player);
		harness.lifecycle.disable(() -> {
			assertEquals(1, harness.tasks.size());
			harness.tasks.clear();
		});
		verify(attachment, never()).remove();
		when(plugin.isEnabled()).thenReturn(true);
		var next = new Registry();
		next.reconcile(plugin, player);
		verify(attachment).remove();

		// An overlapping permission can hide an old attachment until release.
		PermissionAttachment current = mock(PermissionAttachment.class);
		when(player.addAttachment(plugin)).thenReturn(current);
		when(player.getEffectivePermissions()).thenReturn(Set.of());
		next.change("apply", plugin, player, grant, Effect.TempPermission);
		PermissionAttachment hidden = mock(PermissionAttachment.class);
		when(hidden.getPlugin()).thenReturn(plugin);
		when(hidden.getRemovalCallback()).thenReturn(marker.getValue());
		when(info.getAttachment()).thenReturn(hidden);
		when(player.getEffectivePermissions()).thenReturn(Set.of(info));
		next.change("release", plugin, player, grant, Effect.TempPermission);
		var order = inOrder(current, hidden);
		order.verify(current).remove();
		order.verify(hidden).remove();
	}

	@Test
	void migrationRecognizesOnlyTheExactLegacyKeyOnModernServers() {
		AttributeModifier modifier = mock(AttributeModifier.class);
		for (VersionHandle handle : List.of(new com.bencodez.mcperks.version.Only121VersionHandle(),
				new com.bencodez.mcperks.version.Post123VersionHandle())) {
			when(modifier.getKey()).thenReturn(org.bukkit.NamespacedKey.fromString("mcperks:mcperks"));
			assertTrue(handle.isLegacyAttribute(modifier));
			when(modifier.getKey()).thenReturn(org.bukkit.NamespacedKey.fromString("foreign:mcperks"));
			assertFalse(handle.isLegacyAttribute(modifier));
			when(modifier.getKey()).thenReturn(org.bukkit.NamespacedKey.fromString("mcperks:grant/live"));
			assertFalse(handle.isLegacyAttribute(modifier));
		}
		assertFalse(new com.bencodez.mcperks.version.Pre121VersionHandle().isLegacyAttribute(modifier));
	}

	@Test
	void loginWithoutAnyActivePerksStillRemovesTheOldBonus() {
		MCPerksMain plugin = mock(MCPerksMain.class);
		VersionHandle version = mock(VersionHandle.class);
		when(plugin.getVersionHandle()).thenReturn(version);
		Player player = mock(Player.class);
		AttributeInstance target = mock(AttributeInstance.class);
		when(version.getPlayerAttribute(player, "LUCK")).thenReturn(target);
		AttributeModifier old = mock(AttributeModifier.class);
		AttributeModifier active = mock(AttributeModifier.class);
		AttributeModifier foreign = mock(AttributeModifier.class);
		when(target.getModifiers()).thenReturn(List.of(old, active, foreign));
		when(version.isAttribute(plugin, old)).thenReturn(true);
		new com.bencodez.mcperks.perk.EffectHandler(plugin).reconcileModifiers(player);
		verify(target).removeModifier(old);
		verify(target, never()).removeModifier(active);
		verify(target, never()).removeModifier(foreign);
	}

	@Test
	void firstLoginAfterOptingBackInRestoresSuspendedPersonalEffects() {
		MCPerksMain previous = MCPerksMain.plugin;
		try (var config = mockStatic(ConfigPerks.class)) {
			MCPerksMain plugin = mock(MCPerksMain.class, RETURNS_DEEP_STUBS);
			MCPerksMain.plugin = plugin;
			ConfigPerks data = mock(ConfigPerks.class);
			config.when(ConfigPerks::getInstance).thenReturn(data);
			when(data.getPerkDescription(anyString())).thenReturn("");
			when(data.getPerkType("personal")).thenReturn(com.bencodez.mcperks.perk.PerkSystemType.PLAYER);
			Perk grant = spy(new Perk("personal"));
			var id = UUID.randomUUID();
			grant.getEffectedPlayers().add(id.toString());
			grant.setModifiersSuspended(id.toString(), true);
			when(plugin.getPerkHandler().getActivePerks()).thenReturn(new java.util.concurrent.CopyOnWriteArrayList<>(List.of(grant)));
			var event = mock(com.bencodez.advancedcore.listeners.AdvancedCoreLoginEvent.class);
			Player player = mock(Player.class);
			when(player.getUniqueId()).thenReturn(id);
			when(event.getPlayer()).thenReturn(player);
			new com.bencodez.mcperks.listeners.EffectListeners(plugin).onPlayerJoin(event);
			assertEquals(List.of(id.toString()), grant.getEffectedPlayers());
			verify(grant).giveEffect(player);
		} finally {
			MCPerksMain.plugin = previous;
		}
	}

	@SuppressWarnings("unchecked")
	private static Set<String> nodes(Perk perk) throws Exception {
		var method = Perk.class.getDeclaredMethod("temporaryPermissions");
		method.setAccessible(true);
		return (Set<String>) method.invoke(perk);
	}

	private static final class Registry {
		private final Object instance;

		Registry(Object instance) { this.instance = instance; }

		Registry() throws Exception {
			var type = Class.forName("com.bencodez.mcperks.perk.GrantModifiers");
			var constructor = type.getDeclaredConstructor();
			constructor.setAccessible(true);
			instance = constructor.newInstance();
		}

		void change(String action, MCPerksMain plugin, Player player, Perk grant, Effect effect) throws Exception {
			var method = instance.getClass().getDeclaredMethod(action, MCPerksMain.class, Player.class, Perk.class, Effect.class);
			method.setAccessible(true);
			method.invoke(instance, plugin, player, grant, effect);
		}

		void reconcile(MCPerksMain plugin, Player player) throws Exception {
			var method = instance.getClass().getDeclaredMethod("reconcile", MCPerksMain.class, Player.class);
			method.setAccessible(true);
			method.invoke(instance, plugin, player);
		}

		void disconnect(Player player) throws Exception {
			var method = instance.getClass().getDeclaredMethod("disconnect", Player.class);
			method.setAccessible(true);
			method.invoke(instance, player);
		}

		void shutdown(MCPerksMain plugin) throws Exception {
			var method = instance.getClass().getDeclaredMethod("shutdown", MCPerksMain.class);
			method.setAccessible(true);
			method.invoke(instance, plugin);
		}
	}
}
