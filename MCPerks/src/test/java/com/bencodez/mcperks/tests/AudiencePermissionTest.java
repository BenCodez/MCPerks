package com.bencodez.mcperks.tests;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import org.junit.jupiter.api.Test;

import com.bencodez.mcperks.perk.*;
import com.bencodez.mcperks.configs.*;

class AudiencePermissionTest {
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
