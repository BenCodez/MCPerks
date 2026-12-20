package com.bencodez.mcperks.tests.listeners;

import static org.junit.jupiter.api.Assertions.*;

import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.List;

import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Test;

import com.bencodez.mcperks.perk.Effect;

class VeinMiningResourceTest {
    @Test
    void bundledDefinitionIsDisabledAndRecognized() throws Exception {
        try (var stream = getClass().getResourceAsStream("/Perks/VeinMining.yml")) {
            assertNotNull(stream);
            var config = new YamlConfiguration();
            config.load(new InputStreamReader(stream, StandardCharsets.UTF_8));
            assertEquals(Boolean.FALSE, config.get("Enabled"));
            assertEquals(List.of("VeinMining"), config.getStringList("Effects"));
            assertSame(Effect.VeinMining, Effect.fromString(config.getStringList("Effects").get(0)));
            assertEquals(60, config.getInt("TimeLasts"));
            var read = com.bencodez.mcperks.perk.VeinOptions.class.getDeclaredMethod("read",
                    org.bukkit.configuration.file.FileConfiguration.class);
            read.setAccessible(true);
            var options = (com.bencodez.mcperks.perk.VeinOptions) read.invoke(null, config);
            assertEquals(8, options.blocks());
            assertEquals(4, options.distance());
            assertTrue(options.allows(org.bukkit.Material.DIAMOND_ORE, org.bukkit.Material.IRON_PICKAXE));
        }
    }
}
