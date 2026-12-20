package com.bencodez.mcperks.tests;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import org.junit.jupiter.api.Test;

import com.bencodez.mcperks.perk.*;
import com.bencodez.mcperks.configs.*;

class FortuneDefaultsTest {
	@Test
	void oreListUsesKnownMaterialNames() throws Exception {
		var yaml = new org.bukkit.configuration.file.YamlConfiguration();
		try (var stream = getClass().getResourceAsStream("/Perks/Fortune.yml")) {
			yaml.load(new java.io.InputStreamReader(stream, java.nio.charset.StandardCharsets.UTF_8));
		}
		ConfigPerks config = mock(ConfigPerks.class, CALLS_REAL_METHODS);
		doReturn(yaml).when(config).getData("Fortune");
		var blocks = config.getPerkSpecialBlocks("Fortune");
		assertEquals(19, blocks.size());
		assertTrue(blocks.contains(org.bukkit.Material.DEEPSLATE_DIAMOND_ORE));
		assertTrue(blocks.contains(org.bukkit.Material.NETHER_GOLD_ORE));
	}
}
