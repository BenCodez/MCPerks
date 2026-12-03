package com.bencodez.mcperks.perk;

import java.util.List;
import org.bukkit.Material;
import org.bukkit.configuration.file.FileConfiguration;

public record VeinOptions(int blocks, int distance, List<String> materials, List<String> tools) {
    static VeinOptions read(FileConfiguration config) {
        if (config.contains("VeinMining") && !config.isConfigurationSection("VeinMining")) {
            return new VeinOptions(1, 1, List.of(), List.of());
        }
        return new VeinOptions(limit(config, "MaxBlocks", 8, 32), limit(config, "MaxDistance", 4, 8),
                materials(config, "Materials"), materials(config, "Tools"));
    }

    private static int limit(FileConfiguration config, String key, int fallback, int maximum) {
        String path = "VeinMining." + key;
        if (!config.contains(path)) return fallback;
        return Math.max(1, Math.min(maximum, config.getInt(path, 1)));
    }

    private static List<String> materials(FileConfiguration config, String key) {
        String path = "VeinMining." + key;
        if (!config.contains(path)) return List.of();
        List<String> values = config.getStringList(path);
        // Treat a malformed explicit list as a restriction matching nothing.
        return !config.isList(path) || values.size() != config.getList(path).size()
                ? List.of("") : List.copyOf(values);
    }

    public boolean allows(Material ore, Material tool) {
        return (materials.isEmpty() || materials.stream().anyMatch(ore.name()::equalsIgnoreCase))
                && (tools.isEmpty() ? tool.name().endsWith("_PICKAXE")
                        : tools.stream().anyMatch(tool.name()::equalsIgnoreCase));
    }
}
