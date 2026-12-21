package com.bencodez.mcperks.tests;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import org.junit.jupiter.api.Test;

import com.bencodez.mcperks.perk.*;
import com.bencodez.mcperks.configs.*;

class AudiencePermissionTest {
	@Test
	void warnsOnlyWhenGlobalTownyScopeFallsBack() {
		Config config = mock(Config.class);
		var data = new org.bukkit.configuration.file.YamlConfiguration();
		data.set("PerkSystemType", "TOWNY");
		when(config.getData()).thenReturn(data);
		when(config.getPerkSystemType()).thenCallRealMethod();
		var manager = mock(org.bukkit.plugin.PluginManager.class);
		try (var bukkit = mockStatic(org.bukkit.Bukkit.class)) {
			bukkit.when(org.bukkit.Bukkit::getPluginManager).thenReturn(manager);
			assertEquals(PerkSystemType.ALL, config.getPerkSystemType());
			verify(config).warnTownyFallback();
			when(manager.getPlugin("Towny")).thenReturn(mock(org.bukkit.plugin.Plugin.class));
			assertEquals(PerkSystemType.TOWNY, config.getPerkSystemType());
			verify(config, times(1)).warnTownyFallback();
		}
	}

	@Test
	void keepsDifferentPerkNodesIndependent() {
		ConfigPerks config = mock(ConfigPerks.class, CALLS_REAL_METHODS);
		var miner = new org.bukkit.configuration.file.YamlConfiguration();
		var farmer = new org.bukkit.configuration.file.YamlConfiguration();
		miner.set("PerkType", "PERMISSION");
		miner.set("PerkTypePermission", "groups.miners");
		farmer.set("PerkType", "permission");
		farmer.set("PerkTypePermission", "groups.farmers");
		doReturn(miner).when(config).getData("Miner");
		doReturn(farmer).when(config).getData("Farmer");
		assertEquals(PerkSystemType.PERMISSION, config.getPerkType("Miner"));
		assertEquals(PerkSystemType.PERMISSION, config.getPerkType("Farmer"));
		assertEquals("groups.farmers", config.getAudiencePermission("Farmer"));
		assertEquals("groups.miners", config.getAudiencePermission("Miner"));
	}
}
