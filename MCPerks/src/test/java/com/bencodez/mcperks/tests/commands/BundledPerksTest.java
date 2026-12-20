package com.bencodez.mcperks.tests.commands;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import java.lang.reflect.Field;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.logging.Logger;

import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.bencodez.mcperks.MCPerksMain;
import com.bencodez.mcperks.configs.ConfigPerks;
import com.bencodez.mcperks.perk.Effect;

class BundledPerksTest {
    @Test
    void bundledPerksAreEnabledAndOnlyTheTemplateIsReserved(@TempDir Path data) throws Exception {
        Path resources = Path.of(getClass().getResource("/Perks/Example.yml").toURI()).getParent();
        Path destination = Files.createDirectory(data.resolve("Perks"));
        var expected = new HashSet<String>();
        try (var files = Files.newDirectoryStream(resources, "*.yml")) {
            for (Path file : files) {
                String name = file.getFileName().toString();
                var yaml = new YamlConfiguration();
                yaml.load(file.toFile());
                assertEquals(Boolean.TRUE, yaml.get("Enabled"), name);
                var effects = yaml.getStringList("Effects");
                assertFalse(effects.isEmpty(), name);
                for (String effect : effects) {
                    assertNotNull(Effect.fromString(effect.split(":", 2)[0]), name + " " + effect);
                }
                Files.copy(file, destination.resolve(name));
                expected.add(name.substring(0, name.length() - 4));
            }
        }
        assertTrue(expected.remove("Example"));
        assertTrue(expected.containsAll(java.util.List.of("VeinMining", "RightClickHarvest", "AutoBlockRefill")));

        MCPerksMain plugin = mock(MCPerksMain.class);
        when(plugin.getDataFolder()).thenReturn(data.toFile());
        when(plugin.getLogger()).thenReturn(mock(Logger.class));
        Field field = ConfigPerks.class.getDeclaredField("plugin");
        field.setAccessible(true);
        Object previous = field.get(null);
        try {
            ConfigPerks config = new ConfigPerks(plugin);
            assertEquals(expected, new HashSet<>(config.getPerksNames()));
            var bundled = new HashSet<>(expected);
            bundled.add("Example");
            for (String name : bundled) {
                var yaml = config.getData(name);
                assertEquals("24h", yaml.get("CoolDown"), name);
                assertEquals(86400, config.getPerkCoolDown(name), name);
                if (yaml.contains("TimeLasts")) {
                    assertEquals("1m", yaml.get("TimeLasts"), name);
                    assertEquals(60, config.getPerkTimeLasts(name), name);
                }
                var potions = yaml.getConfigurationSection("Potions");
                if (potions != null) {
                    for (String potion : potions.getKeys(false)) {
                        assertEquals("1m", potions.get(potion + ".Duration"), name);
                        assertEquals(60, config.getPerkPotionDuraton(name, potion), name);
                    }
                }
            }
        } finally {
            field.set(null, previous);
        }
    }
}
