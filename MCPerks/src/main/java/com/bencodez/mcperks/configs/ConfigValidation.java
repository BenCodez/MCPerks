package com.bencodez.mcperks.configs;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.function.Predicate;

import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.command.CommandSender;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.entity.Player;
import org.bukkit.potion.PotionEffectType;

import com.bencodez.advancedcore.api.command.CommandHandler;
import com.bencodez.mcperks.MCPerksMain;
import com.bencodez.mcperks.perk.Effect;
import com.bencodez.mcperks.perk.PerkSystemType;
import com.bencodez.mcperks.scheduling.OwnerTasks;

/** Inspect on-disk YAML without constructing perks or invoking the file-creating loader. */
public final class ConfigValidation {
	private static final String PERMISSION = "MCPerks.Admin.Diagnose";

	private ConfigValidation() {}

	public static void register(MCPerksMain main) {
		for (String[] syntax : List.of(new String[] {"Validate"}, new String[] {"Validate", "(Perk)"})) {
			main.getCommands().add(new CommandHandler(main, syntax, PERMISSION, "Validate configuration without reloading") {
				@Override
				public void execute(CommandSender sender, String[] args) {
					validate(main, sender, args.length == 2 ? args[1] : null);
				}
			});
		}
	}

	public static void validate(MCPerksMain main, CommandSender sender, String filter) {
		if (!sender.hasPermission(PERMISSION)) {
			sender.sendMessage("Permission denied.");
			return;
		}
		Path root = main.getDataFolder().toPath();
		main.getBukkitScheduler().runTaskAsynchronously(main, () -> {
			var files = new TreeMap<String, String>();
			var issues = new ArrayList<String>();
			read(root.resolve("Config.yml"), "Config.yml", files, issues);
			if (filter == null) read(root.resolve("Lang.yml"), "Lang.yml", files, issues);
			try (var entries = Files.newDirectoryStream(root.resolve("Perks"), "*.yml")) {
				for (Path path : entries) {
					String name = path.getFileName().toString();
					if (filter == null || name.equalsIgnoreCase(filter + ".yml")) {
						read(path, "Perks/" + name, files, issues);
					}
				}
			} catch (IOException e) {
				issues.add("Perks: cannot list directory");
			}
			if (!main.isEnabled()) return;
			main.getBukkitScheduler().runTask(main, () -> {
				if (!main.isEnabled()) return;
				var lines = inspect(files, issues, name -> main.getServer().getPluginManager().isPluginEnabled(name));
				Runnable reply = () -> {
					if (main.isEnabled() && sender.hasPermission(PERMISSION)) lines.forEach(sender::sendMessage);
				};
				if (sender instanceof Player player) OwnerTasks.run(main, player, reply, () -> {});
				else reply.run();
			});
		});
	}

	private static void read(Path path, String name, Map<String, String> files, List<String> issues) {
		try {
			if (Files.isRegularFile(path, LinkOption.NOFOLLOW_LINKS)) files.put(name, Files.readString(path));
			else issues.add(name + ": missing or not a regular file");
		} catch (IOException e) {
			issues.add(name + ": cannot read file");
		}
	}

	static List<String> inspect(Map<String, String> files, List<String> issues, Predicate<String> enabled) {
		int count = 0;
		for (var entry : files.entrySet()) {
			String name = entry.getKey();
			var yaml = new YamlConfiguration();
			try {
				yaml.loadFromString(entry.getValue());
			} catch (Exception invalid) {
				// Parser messages may contain database credentials or command text.
				issues.add(name + ": invalid YAML");
				continue;
			}
			List<String> problems = new ArrayList<>();
			if (name.equals("Config.yml") || name.startsWith("Perks/")) {
				if (yaml.contains("CountDownTimes") && !yaml.isList("CountDownTimes")) {
					problems.add("CountDownTimes: expected a list");
				}
				for (String entryTime : yaml.getStringList("CountDownTimes")) {
					try {
						if (PerkDuration.seconds(entryTime) <= 0) throw new IllegalArgumentException();
					} catch (IllegalArgumentException | ArithmeticException invalid) {
						problems.add("CountDownTimes: expected positive durations");
					}
				}
			}
			if (name.equals("Config.yml")) {
				scope(yaml, "PerkSystemType", enabled, problems);
				try {
					PerkDuration.hideTicks(yaml.get("BossBar.HideInDelay"));
				} catch (IllegalArgumentException | ArithmeticException invalid) {
					problems.add("BossBar.HideInDelay: invalid delay");
				}
				for (String effect : yaml.getStringList("PrecisionMode.Effects")) {
					if (!List.of("TreeHarvest", "AutoPlant", "Fortune", "Farmer", "IncreaseMiningArea", "VeinMining")
							.stream().anyMatch(effect.trim()::equalsIgnoreCase)) problems.add("PrecisionMode.Effects: unsupported " + effect);
				}
			} else if (name.startsWith("Perks/")) {
				count++;
				checkPerk(yaml, enabled, problems);
			}
			for (String problem : problems) issues.add(name + " " + problem);
		}
		if (count == 0) issues.add("No matching readable perk files.");
		var result = new ArrayList<String>();
		result.add("MCPerks validation: " + count + " perk files parsed, " + issues.size() + " findings.");
		result.addAll(issues.stream().limit(50).toList());
		if (issues.size() > 50) result.add("Showing 50 findings. Use /mcperks validate <perk> to narrow the report.");
		return result;
	}

	private static void scope(YamlConfiguration yaml, String key, Predicate<String> enabled, List<String> problems) {
		String scope = yaml.getString(key, "");
		if (scope.isEmpty()) return;
		if (java.util.Arrays.stream(PerkSystemType.values()).noneMatch(t -> t.name().equalsIgnoreCase(scope))) {
			problems.add(key + ": unknown scope");
		}
		String audience = yaml.getString(key + "Permission", "").trim();
		if ("PERMISSION".equalsIgnoreCase(scope) && (audience.isBlank() || audience.equalsIgnoreCase("Permission here"))) {
			problems.add(key + "Permission: missing audience permission");
		}
		for (String dependency : List.of("Towny", "Factions")) {
			if (scope.equalsIgnoreCase(dependency) && !enabled.test(dependency)) problems.add(key + ": missing " + dependency);
		}
	}

	private static void duration(YamlConfiguration yaml, String key, List<String> problems) {
		if (!yaml.contains(key)) return;
		try {
			int seconds = PerkDuration.seconds(yaml.get(key));
			if (key.endsWith(".Duration") && (seconds < -1 || seconds > Integer.MAX_VALUE / 20)) {
				problems.add(key + ": outside potion tick range");
			}
		} catch (IllegalArgumentException | ArithmeticException invalid) {
			problems.add(key + ": invalid duration");
		}
	}

	@SuppressWarnings("deprecation")
	private static void checkPerk(YamlConfiguration yaml, Predicate<String> enabled, List<String> problems) {
		scope(yaml, "PerkType", enabled, problems);
		if (!yaml.isBoolean("Enabled")) problems.add("Enabled: expected true or false");
		for (String key : List.of("TimeLasts", "CoolDown", "GlobalCoolDown", "ReActivateEffectsTimer")) {
			duration(yaml, key, problems);
		}
		if (yaml.isString("Item.Material") && Material.getMaterial(yaml.getString("Item.Material")) == null) {
			problems.add("Item.Material: unknown menu material");
		}
		if (yaml.contains("Effects") && !yaml.isList("Effects")) problems.add("Effects: expected a list");
		boolean veinMining = false;
		boolean needsBareKeys = false;
		for (String line : yaml.getStringList("Effects")) {
			Effect effect = Effect.fromString(line.split(":", 2)[0]);
			if (effect == Effect.VeinMining) veinMining = true;
			if (effect != null && effect.isEffect(Effect.AutoPlant, Effect.TreeHarvest, Effect.IncreaseMiningArea,
					Effect.AutoBlockRefill, Effect.RightClickHarvest)) needsBareKeys = true;
			if (effect == null) problems.add("Effects: unknown effect " + line.split(":", 2)[0]);
			if (effect != null && effect.isEffect(Effect.RandomToolRepair, Effect.ToolRepair, Effect.RandomArmorRepair,
					Effect.ArmorRepair, Effect.RandomAllRepair, Effect.AllRepair) && line.contains(":")) {
				String value = line.substring(line.indexOf(':') + 1).trim();
				try {
					PerkDuration.repairMillis(value);
				} catch (IllegalArgumentException | ArithmeticException invalid) {
					problems.add("Effects: invalid " + effect + " interval");
				}
			}
			if (effect == Effect.McmmoXP && !enabled.test("mcMMO")) problems.add("Effects: mcMMO unavailable");
			if (effect == Effect.TempPermission && (!line.contains(":") || line.split(":", 2)[1].isBlank())) {
				problems.add("Effects: TempPermission needs a node");
			}
		}
		for (String key : List.of("Blocks", "WhitelistedBlocks", "BlacklistedBlocks", "WhitelistedTools",
				"SpecialDrops", "VeinMining.Materials", "VeinMining.Tools")) {
			if (yaml.contains(key) && !yaml.isList(key)) problems.add(key + ": expected a list");
			for (String material : yaml.getStringList(key)) {
				if (key.equals("WhitelistedTools") && material.equals("HOES")) continue;
				String lookup = key.startsWith("VeinMining.") ? material.toUpperCase(java.util.Locale.ROOT) : material;
				if (Material.getMaterial(lookup) == null) problems.add(key + ": unknown material " + material);
			}
		}
		if (!java.util.Collections.disjoint(yaml.getStringList("WhitelistedBlocks"), yaml.getStringList("BlacklistedBlocks"))) {
			problems.add("WhitelistedBlocks: overlaps BlacklistedBlocks");
		}
		var potions = yaml.getConfigurationSection("Potions");
		if (potions != null) for (String potion : potions.getKeys(false)) {
			if (PotionEffectType.getByName(potion) == null) problems.add("Potions." + potion + ": unknown potion");
			duration(yaml, "Potions." + potion + ".Duration", problems);
		}
		var enchants = yaml.getConfigurationSection("RequiredEnchants");
		if (enchants != null) for (String enchant : enchants.getKeys(false)) {
			try {
				if (!knownEnchant(enchant, veinMining && !needsBareKeys, key -> Enchantment.getByKey(key) != null) || !enchants.isInt(enchant)) {
					problems.add("RequiredEnchants." + enchant + ": check name and level");
				}
			} catch (IllegalArgumentException invalid) {
				problems.add("RequiredEnchants: invalid enchantment key");
			}
		}
	}

	private static boolean knownEnchant(String name, boolean namespaced, Predicate<NamespacedKey> lookup) {
		if (!namespaced && name.contains(":")) return false;
		NamespacedKey key = NamespacedKey.fromString(name);
		return key != null && lookup.test(key);
	}
}
