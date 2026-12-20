package com.bencodez.mcperks.tests.listeners;

import static org.junit.jupiter.api.Assertions.*;

import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.List;

import org.bukkit.Material;
import org.mockito.Mockito;
import com.bencodez.mcperks.configs.ConfigPerks;
import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Test;

import com.bencodez.mcperks.perk.Effect;

class RightClickHarvestResourceTest {
    @Test
    void bundledDefinitionIsEnabledAndRecognized() throws Exception {
        try (var stream = getClass().getResourceAsStream("/Perks/RightClickHarvest.yml")) {
            assertNotNull(stream);
            var config = new YamlConfiguration();
            config.load(new InputStreamReader(stream, StandardCharsets.UTF_8));
            assertEquals(Boolean.TRUE, config.get("Enabled"));
            assertEquals(List.of("RightClickHarvest"), config.getStringList("Effects"));
            assertSame(Effect.RightClickHarvest, Effect.fromString(config.getStringList("Effects").get(0)));
            assertEquals("1m", config.getString("TimeLasts"));
            assertEquals(List.of("HOES"), config.getStringList("WhitelistedTools"));
            var loader = Mockito.mock(ConfigPerks.class);
            Mockito.when(loader.getData("Crop")).thenReturn(config);
            Mockito.when(loader.getPerkWhiteListedTools("Crop")).thenCallRealMethod();
            var tools = loader.getPerkWhiteListedTools("Crop");
            assertTrue(tools.containsAll(List.of(Material.WOODEN_HOE, Material.STONE_HOE, Material.IRON_HOE,
                    Material.GOLDEN_HOE, Material.DIAMOND_HOE, Material.NETHERITE_HOE)));
            for (Material material : Material.values()) {
                boolean hoe = material.name().endsWith("_HOE") && !material.name().startsWith("LEGACY_");
                assertEquals(hoe, tools.contains(material), material.name());
            }
            config.set("WhitelistedTools", new java.util.ArrayList<>(List.of("IRON_HOE")));
            assertEquals(List.of(Material.IRON_HOE), loader.getPerkWhiteListedTools("Crop"));
            config.set("WhitelistedTools", new java.util.ArrayList<>());
            assertTrue(loader.getPerkWhiteListedTools("Crop").isEmpty());
        }
    }
}
