package com.bencodez.mcperks.tests;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import org.junit.jupiter.api.Test;

import com.bencodez.mcperks.perk.*;
import com.bencodez.mcperks.configs.*;

class ConfigValidationTest {
	@Test
	void identifiesMissingTownyAtBothScopes() throws Exception {
		var inspect = ConfigValidation.class.getDeclaredMethod("inspect", java.util.Map.class,
				java.util.List.class, java.util.function.Predicate.class);
		inspect.setAccessible(true);
		var issues = new java.util.ArrayList<String>();
		var files = java.util.Map.of("Config.yml", "PerkSystemType: TOWNY",
				"Perks/Local.yml", "Enabled: true\nPerkType: TOWNY");
		inspect.invoke(null, files, issues, (java.util.function.Predicate<String>) name -> false);
		assertTrue(issues.contains("Config.yml PerkSystemType: missing Towny"));
		assertTrue(issues.contains("Perks/Local.yml PerkType: missing Towny"));
		issues.clear();
		inspect.invoke(null, files, issues, (java.util.function.Predicate<String>) "Towny"::equals);
		assertTrue(issues.isEmpty(), issues.toString());
	}

	@Test
	void permissionDeniedBeforeReadingFiles() {
		var main = mock(com.bencodez.mcperks.MCPerksMain.class);
		var sender = mock(org.bukkit.command.CommandSender.class);
		ConfigValidation.validate(main, sender, "../Config");
		verify(sender).sendMessage("Permission denied.");
		verifyNoInteractions(main);
	}

	@Test
	void reportsPathsWithoutLeakingConfiguration() throws Exception {
		var inspect = ConfigValidation.class.getDeclaredMethod("inspect", java.util.Map.class,
				java.util.List.class, java.util.function.Predicate.class);
		inspect.setAccessible(true);
		var issues = new java.util.ArrayList<String>();
		var files = java.util.Map.of("Config.yml", "Database: [secret-password",
				"Perks/Miner.yml", "Enabled: true\nPerkType: PERMISSION\nCoolDown: 2hx\nEffects: [Bogus, McmmoXP, 'ToolRepair:0s']");
		inspect.invoke(null, files, issues, (java.util.function.Predicate<String>) name -> false);
		String report = String.join(" ", issues);
		assertFalse(report.contains("secret-password"));
		assertTrue(report.contains("Config.yml: invalid YAML"));
		assertTrue(report.contains("Miner.yml CoolDown"));
		assertTrue(report.contains("PerkTypePermission"));
		assertTrue(report.contains("Bogus"));
		assertTrue(report.contains("mcMMO"));
		assertTrue(report.contains("invalid ToolRepair interval"));
	}

	@Test
	void acceptsRuntimeTimerSyntax() throws Exception {
		var inspect = ConfigValidation.class.getDeclaredMethod("inspect", java.util.Map.class,
				java.util.List.class, java.util.function.Predicate.class);
		inspect.setAccessible(true);
		var issues = new java.util.ArrayList<String>();
		var files = java.util.Map.of("Perks/Reward.yml", "Enabled: true\nActivationEffect: {}",
				"Perks/Crop.yml", "Enabled: true\nEffects: [RightClickHarvest]\nWhitelistedTools: [HOES]",
				"Config.yml", "CountDownTimes: ['10s', '3', 1]",
				"Perks/Tools.yml", "Enabled: true\nEffects: ['ToolRepair:5s', 'RandomAllRepair:5000ms']");
		inspect.invoke(null, files, issues, (java.util.function.Predicate<String>) name -> true);
		assertTrue(issues.isEmpty(), issues.toString());
	}

	@Test
	void acceptsTheSameEnchantmentKeysAsVeinMining() throws Exception {
		var method = ConfigValidation.class.getDeclaredMethod("knownEnchant", String.class, boolean.class,
				java.util.function.Predicate.class);
		method.setAccessible(true);
		java.util.function.Predicate<org.bukkit.NamespacedKey> lookup = key ->
				key.toString().equals("minecraft:fortune") || key.toString().equals("custom:ore_bonus");
		for (String valid : java.util.List.of("fortune", "minecraft:fortune", "custom:ore_bonus")) {
			assertEquals(true, method.invoke(null, valid, true, lookup));
		}
		assertEquals(false, method.invoke(null, "minecraft:fortune", false, lookup));
		assertEquals(true, method.invoke(null, "fortune", false, lookup));
		for (String invalid : java.util.List.of("minecraft:unknown", "bad key", "a:b:c")) {
			assertEquals(false, method.invoke(null, invalid, true, lookup));
		}
	}
}
