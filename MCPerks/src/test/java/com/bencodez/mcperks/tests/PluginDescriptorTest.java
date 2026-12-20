package com.bencodez.mcperks.tests;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import org.junit.jupiter.api.Test;

import com.bencodez.mcperks.perk.*;
import com.bencodez.mcperks.configs.*;

class PluginDescriptorTest {
	@Test
	void integrationsRemainOptionalAndAdminPermissionsAreExplicit() throws Exception {
		var descriptor = new org.bukkit.configuration.file.YamlConfiguration();
		try (var stream = getClass().getResourceAsStream("/plugin.yml")) {
			descriptor.load(new java.io.InputStreamReader(stream, java.nio.charset.StandardCharsets.UTF_8));
		}
		assertFalse(descriptor.contains("depend"));
		assertFalse(descriptor.contains("commands.mcperksdiagnose"));
		assertTrue(descriptor.getStringList("commands.mcperks.aliases").containsAll(java.util.List.of("mcp", "perks")));
		assertTrue(descriptor.getStringList("softdepend").containsAll(java.util.List.of(
				"VotingPlugin", "Vault", "RoseStacker", "PlaceholderAPI", "mcMMO", "Towny", "Factions")));
		for (String node : java.util.List.of("Edit", "Reload", "Admin.Diagnose", "GUI", "Help", "AllPerks")) {
			assertEquals("op", descriptor.getString("permissions.MCPerks." + node + ".default"));
		}
	}
}
