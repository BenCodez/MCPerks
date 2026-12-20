package com.bencodez.mcperks.tests.configs;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Test;

import com.bencodez.mcperks.configs.ConfigPerks;

class PerkDurationTest {
	private ConfigPerks load(String yaml) throws Exception {
		YamlConfiguration data = new YamlConfiguration();
		data.loadFromString(yaml);
		ConfigPerks config = mock(ConfigPerks.class, CALLS_REAL_METHODS);
		doReturn(data).when(config).getData("Test");
		return config;
	}

	@Test
	void acceptsSimpleApiDurationsInPerkFiles() throws Exception {
		ConfigPerks config = load("""
				CoolDown: 24h
				TimeLasts: '24h'
				GlobalCoolDown: 1h30m
				ReActivateEffectsTimer: 2 minutes 0s
				Potions:
				  SPEED:
				    Duration: 45s
				""");
		assertEquals(86400, config.getPerkCoolDown("Test"));
		assertEquals(86400, config.getPerkTimeLasts("Test"));
		assertEquals(5400, config.getPerkServerWideCoolDown("Test"));
		assertEquals(120, config.getPerkReActivateEffectsTimer("Test"));
		assertEquals(45, config.getPerkPotionDuraton("Test", "SPEED"));
		assertEquals(2592000, load("TimeLasts: 30d").getPerkTimeLasts("Test"));
	}

	@Test
	void preservesExistingSecondsSentinelsAndMissingValues() throws Exception {
		ConfigPerks config = load("CoolDown: 86400\nTimeLasts: -1\nGlobalCoolDown: '60'\nPotions: {SPEED: {Duration: -1}}");
		assertEquals(86400, config.getPerkCoolDown("Test"));
		assertEquals(-1, config.getPerkTimeLasts("Test"));
		assertEquals(60, config.getPerkServerWideCoolDown("Test"));
		assertEquals(-1, config.getPerkPotionDuraton("Test", "SPEED"));
		assertEquals(-1, config.getPerkReActivateEffectsTimer("Test"));
		ConfigPerks empty = load("");
		assertEquals(0, empty.getPerkTimeLasts("Test"));
		assertEquals(0, empty.getPerkCoolDown("Test"));
		assertEquals(0, empty.getPerkServerWideCoolDown("Test"));
		assertEquals(0, load("TimeLasts: 0").getPerkTimeLasts("Test"));
	}

	@Test
	void rejectsTyposAndOverflowInsteadOfShorteningCooldowns() throws Exception {
		for (String value : new String[] { "24hx", "1h !", "500ms", "2147483647s1s", "999999999999999999999h",
				"18446744073709551616" }) {
			ConfigPerks config = load("CoolDown: " + value);
			var error = assertThrows(IllegalArgumentException.class, () -> config.getPerkCoolDown("Test"));
			assertTrue(error.getMessage().contains("CoolDown"));
		}
	}
}
