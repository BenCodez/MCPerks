package com.bencodez.mcperks.tests.listeners;

import static org.junit.jupiter.api.Assertions.*;

import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.List;

import org.bukkit.Material;
import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Test;

import com.bencodez.mcperks.perk.Effect;

class VeinMiningResourceTest {
    @Test
    void bundledDefinitionIsEnabledAndRecognized() throws Exception {
        try (var stream = getClass().getResourceAsStream("/Perks/VeinMining.yml")) {
            assertNotNull(stream);
            var config = new YamlConfiguration();
            config.load(new InputStreamReader(stream, StandardCharsets.UTF_8));
            assertEquals(Boolean.TRUE, config.get("Enabled"));
            assertEquals(List.of("VeinMining"), config.getStringList("Effects"));
            assertSame(Effect.VeinMining, Effect.fromString(config.getStringList("Effects").get(0)));
            assertEquals("1m", config.getString("TimeLasts"));
            var read = com.bencodez.mcperks.perk.VeinOptions.class.getDeclaredMethod("read",
                    org.bukkit.configuration.file.FileConfiguration.class);
            read.setAccessible(true);
            var options = (com.bencodez.mcperks.perk.VeinOptions) read.invoke(null, config);
            assertEquals(8, options.blocks());
            assertEquals(4, options.distance());
            assertTrue(options.allows(Material.DIAMOND_ORE, Material.IRON_PICKAXE));
            assertEquals(19, options.materials().size());
            for (String ore : List.of("COAL", "COPPER", "IRON", "GOLD", "REDSTONE", "LAPIS", "DIAMOND", "EMERALD")) {
                for (String prefix : List.of("", "DEEPSLATE_")) {
                    Material material = Material.valueOf(prefix + ore + "_ORE");
                    assertTrue(options.allows(material, Material.DIAMOND_PICKAXE), material.name());
                }
            }
            for (Material material : List.of(Material.NETHER_GOLD_ORE, Material.NETHER_QUARTZ_ORE, Material.ANCIENT_DEBRIS)) {
                assertTrue(options.allows(material, Material.DIAMOND_PICKAXE), material.name());
            }
            assertFalse(options.allows(Material.STONE, Material.DIAMOND_PICKAXE));
        }
    }
}
