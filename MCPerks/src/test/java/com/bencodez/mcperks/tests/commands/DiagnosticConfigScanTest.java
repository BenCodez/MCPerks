package com.bencodez.mcperks.tests.commands;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.lang.reflect.Field;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.logging.Logger;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.bencodez.mcperks.MCPerksMain;
import com.bencodez.mcperks.configs.Config;
import com.bencodez.mcperks.configs.ConfigPerks;

class DiagnosticConfigScanTest {
	@Test
	void distinguishesMalformedYamlInvalidEnabledAndDeliberatelyDisabled(@TempDir Path data) throws Exception {
		Path perks = Files.createDirectory(data.resolve("Perks"));
		Files.writeString(perks.resolve("Broken.yml"), "Enabled: [\n");
		Files.writeString(perks.resolve("WrongType.yml"), "Enabled: 'true'\n");
		Files.writeString(perks.resolve("Disabled.yml"), "Enabled: false\n");
		Files.writeString(perks.resolve("Enabled.yml"), "Enabled: true\nDisabledWorlds: restricted\n");
		Files.writeString(perks.resolve("Example.yml"), "Enabled: true\n");

		MCPerksMain plugin = mock(MCPerksMain.class);
		when(plugin.getDataFolder()).thenReturn(data.toFile());
		when(plugin.getLogger()).thenReturn(mock(Logger.class));
		Config global = mock(Config.class);
		when(plugin.getConfigFile()).thenReturn(global);
		when(global.getDisabledWorlds()).thenReturn(new ArrayList<>(List.of("default_world")));
		Field configPlugin = ConfigPerks.class.getDeclaredField("plugin");
		configPlugin.setAccessible(true);
		Object previous = configPlugin.get(null);
		try {
			ConfigPerks config = new ConfigPerks(plugin);
			Map<String, String> rejected = new HashMap<>();
			assertEquals(List.of("Enabled"), config.getPerksNames(rejected::put));
			assertEquals(Map.of(
					"Broken", "invalid YAML; see server log",
					"WrongType", "invalid configuration: Enabled must be a boolean",
					"Disabled", "disabled configuration"), rejected);
			assertEquals(List.of("Enabled"), config.getPerksNames());
			AtomicBoolean invalidOverride = new AtomicBoolean();
			assertEquals(List.of("default_world"), config.getPerkDisabledWorlds("Enabled", invalidOverride::set));
			assertTrue(invalidOverride.get());
		} finally {
			configPlugin.set(null, previous);
		}
	}
}
