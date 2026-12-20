package com.bencodez.mcperks.perk;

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

import com.bencodez.mcperks.MCPerksMain;
import com.bencodez.mcperks.configs.Config;
import com.bencodez.mcperks.configs.ConfigPerks;
import com.bencodez.mcperks.version.VersionHandle;

class GrantModifiersTest {
	@Test
	void loadingAndReloadingAnotherDefinitionDoesNotChangeExistingGrants() {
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
			assertEquals(Set.of("a", "b", "example.use"), small.temporaryPermissions());
			assertEquals(Set.of("c"), large.temporaryPermissions());
			when(data.getPerkEffects("typo")).thenReturn(new ArrayList<>(List.of("Fortun:50")));
			assertThrows(IllegalArgumentException.class, () -> new Perk("typo"));
			assertTrue(new Perk("empty").getEffects().isEmpty());
		}
	}

	@Test
	void overlappingNodesHaveIndependentLifetimes() {
		GrantModifiers grants = new GrantModifiers();
		MCPerksMain plugin = mock(MCPerksMain.class);
		Player player = mock(Player.class);
		when(player.getUniqueId()).thenReturn(UUID.randomUUID());
		PermissionAttachment first = mock(PermissionAttachment.class);
		PermissionAttachment second = mock(PermissionAttachment.class);
		when(player.addAttachment(plugin)).thenReturn(first, second);
		Perk a = mock(Perk.class), b = mock(Perk.class);
		when(a.temporaryPermissions()).thenReturn(Set.of("shared", "a"));
		when(b.temporaryPermissions()).thenReturn(Set.of("shared", "b"));
		grants.apply(plugin, player, a, Effect.TempPermission);
		grants.apply(plugin, player, a, Effect.TempPermission);
		grants.apply(plugin, player, b, Effect.TempPermission);
		verify(player, times(2)).addAttachment(plugin);
		verify(first).setPermission("shared", true);
		verify(second).setPermission("shared", true);
		verify(second, never()).setPermission("a", true);
		grants.release(plugin, player, a, Effect.TempPermission);
		grants.release(plugin, player, a, Effect.TempPermission);
		verify(first).remove();
		verify(second, never()).remove();
		grants.disconnect(player);
		verify(second).remove();
		when(b.modifiersSuspended(player.getUniqueId().toString())).thenReturn(true);
		grants.apply(plugin, player, b, Effect.TempPermission);
		verify(player, times(2)).addAttachment(plugin);
	}

	@Test
	void releasingOneGrantLeavesTheOtherAndForeignModifiersAlone() {
		GrantModifiers grants = new GrantModifiers();
		MCPerksMain plugin = mock(MCPerksMain.class);
		Config config = mock(Config.class);
		when(plugin.getConfigFile()).thenReturn(config);
		VersionHandle version = mock(VersionHandle.class);
		when(plugin.getVersionHandle()).thenReturn(version);
		Player player = mock(Player.class);
		when(player.getUniqueId()).thenReturn(UUID.randomUUID());
		AttributeInstance target = mock(AttributeInstance.class);
		when(player.getAttribute(any())).thenReturn(target);
		AttributeModifier first = mock(AttributeModifier.class), second = mock(AttributeModifier.class);
		AttributeModifier foreign = mock(AttributeModifier.class);
		when(version.getModifier(2, Operation.ADD_NUMBER)).thenReturn(first);
		when(version.getModifier(5, Operation.ADD_NUMBER)).thenReturn(second);
		Perk a = mock(Perk.class), b = mock(Perk.class);
		when(a.getIncreasePercent(Effect.IncreaseLuck)).thenReturn(2.0);
		when(b.getIncreasePercent(Effect.IncreaseLuck)).thenReturn(5.0);
		grants.apply(plugin, player, a, Effect.IncreaseLuck);
		grants.apply(plugin, player, b, Effect.IncreaseLuck);
		when(target.getModifiers()).thenReturn(List.of(first, second, foreign));
		grants.apply(plugin, player, b, Effect.IncreaseLuck);
		verify(target).addModifier(first);
		verify(target).addModifier(second);
		grants.release(plugin, player, a, Effect.IncreaseLuck);
		verify(target).removeModifier(first);
		verify(target, never()).removeModifier(second);
		grants.shutdown();
		verify(target).removeModifier(second);
		verify(target, never()).removeModifier(foreign);
	}
}
