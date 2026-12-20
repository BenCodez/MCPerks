package com.bencodez.mcperks.tests.listeners;

import static org.junit.jupiter.api.Assertions.*;

import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.List;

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
            assertEquals(List.of("IRON_HOE"), config.getStringList("WhitelistedTools"));
        }
    }
}
