package com.bencodez.mcperks.configs;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.Set;
import java.util.function.BiConsumer;
import java.util.function.Consumer;

import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.Material;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.InvalidConfigurationException;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.EntityType;
import org.bukkit.inventory.ItemStack;

import com.bencodez.mcperks.MCPerksMain;
import com.bencodez.mcperks.perk.PerkSystemType;
import com.bencodez.simpleapi.array.ArrayUtils;

// TODO: Auto-generated Javadoc
/**
 * The Class ConfigPerks.
 */
public class ConfigPerks {

	/** The instance. */
	static ConfigPerks instance = new ConfigPerks();

	/** The plugin. */
	static MCPerksMain plugin = MCPerksMain.plugin;

	/**
	 * Gets the single instance of ConfigPerks.
	 *
	 * @return single instance of ConfigPerks
	 */
	public static ConfigPerks getInstance() {
		return instance;
	}

	/**
	 * Instantiates a new config vote sites.
	 */
	private ConfigPerks() {
	}

	/**
	 * Instantiates a new config vote sites.
	 *
	 * @param plugin the plugin
	 */
	public ConfigPerks(MCPerksMain plugin) {
		ConfigPerks.plugin = plugin;
	}

	@SuppressWarnings("unchecked")
	public ArrayList<String> getCommands(String perk) {
		return (ArrayList<String>) getData(perk).getList("Commands", new ArrayList<String>());
	}

	@SuppressWarnings("unchecked")
	public ArrayList<String> getGlobalCommands(String perk) {
		return (ArrayList<String>) getData(perk).getList("GlobalCommands", new ArrayList<String>());
	}

	@SuppressWarnings("unchecked")
	public ArrayList<String> getDisableCommands(String perk) {
		return (ArrayList<String>) getData(perk).getList("DisableCommands", new ArrayList<String>());
	}

	/**
	 * Gets the data.
	 *
	 * @param perk the site name
	 * @return the data
	 */
	public FileConfiguration getData(String perk) {
		File dFile = getPerkFile(perk);
		FileConfiguration data = YamlConfiguration.loadConfiguration(dFile);
		return data;
	}

	public String getCountDownEffectPath() {
		return "CountDownEffect";
	}

	public boolean getOnlyGiveOnce(String perk) {
		return getData(perk).getBoolean("OnlyGiveOnce", false);
	}

	@SuppressWarnings("unchecked")
	public ArrayList<String> getCountDownTimes(String perk) {
		return (ArrayList<String>) getData(perk).getList("CountDownTimes", plugin.getConfigFile().getCountDownTimes());
	}

	public String getDeactivationEffect() {
		return "DeactivationEffect";
	}

	public String getActivationEffectPath() {
		return "ActivationEffect";
	}

	@SuppressWarnings("unchecked")
	public ArrayList<String> getFlyWorlds(String perk) {
		ArrayList<String> worlds = (ArrayList<String>) getData(perk).getList("FlyWorlds", new ArrayList<String>());
		if (worlds.size() == 0) {
			worlds = new ArrayList<String>();
			worlds.add("world");
		}
		return worlds;
	}

	@SuppressWarnings("unchecked")
	public ArrayList<String> getLoreActive(String perk) {
		return (ArrayList<String>) getData(perk).getList("Lore.Active", plugin.getConfigFile().getLoreActive());
	}

	@SuppressWarnings("unchecked")
	public ArrayList<String> getLoreAvailable(String perk) {
		return (ArrayList<String>) getData(perk).getList("Lore.Available", plugin.getConfigFile().getLoreAvailable());
	}

	@SuppressWarnings("unchecked")
	public ArrayList<String> getLoreInCoolDown(String perk) {
		return (ArrayList<String>) getData(perk).getList("Lore.InCoolDown", plugin.getConfigFile().getLoreInCoolDown());
	}

	@SuppressWarnings("unchecked")
	public ArrayList<String> getLoreLimitReached(String perk) {
		return (ArrayList<String>) getData(perk).getList("Lore.LimitReached",
				plugin.getConfigFile().getLoreLimitReached());
	}

	@SuppressWarnings("deprecation")
	public String getPerkActivated(String perk) {
		return getData(perk).getString("Lang.PerkActivated", Lang.getInstance().getPerkActivated());
	}

	@SuppressWarnings("deprecation")
	public String getPerkActivatedTimed(String perk) {
		return getData(perk).getString("Lang.PerkActivatedTimed", Lang.getInstance().getPerkActivatedTimed());
	}

	@SuppressWarnings("deprecation")
	public String getPerkAddedToQue(String perk) {
		var config = getData(perk);
		return config.getString("Lang.PerkAddedToQueue",
				config.getString("Lang.PerkAddedToQue", Lang.getInstance().getPerkAddedToQue()));
	}

	@SuppressWarnings("unchecked")
	public ArrayList<String> getPerkAliases(String perk) {
		return (ArrayList<String>) getData(perk).getList("Aliases", new ArrayList<String>());
	}

	@SuppressWarnings("deprecation")
	public String getPerkAlreayActive(String perk) {
		var config = getData(perk);
		return config.getString("Lang.PerkAlreadyActive",
				config.getString("Lang.PerkAlreayActive", Lang.getInstance().getPerkAlreayActive()));
	}

	private int durationSeconds(String perk, String path, int fallback) {
		Object value = getData(perk).get(path);
		if (value == null) {
			return fallback;
		}
		try {
			return PerkDuration.seconds(value);
		} catch (IllegalArgumentException | ArithmeticException ex) {
			throw new IllegalArgumentException("Invalid duration in " + perk + ".yml at " + path + ": " + value, ex);
		}
	}

	public int getPerkCoolDown(String perk) {
		return durationSeconds(perk, "CoolDown", 0);
	}

	public int getPerkReActivateEffectsTimer(String perk) {
		return durationSeconds(perk, "ReActivateEffectsTimer", -1);
	}

	@SuppressWarnings("deprecation")
	public String getPerkDeactivated(String perk) {
		return getData(perk).getString("Lang.PerkDeactivated", Lang.getInstance().getPerkDeactivated());
	}

	public String getPerkDescription(String perk) {
		String str = getData(perk).getString("Description");
		if (str != null) {
			return str;
		}
		return "Issue perk " + perk;
	}

	@SuppressWarnings("unchecked")
	public ArrayList<String> getPerkEffects(String perk) {
		return (ArrayList<String>) getData(perk).getList("Effects", new ArrayList<String>());
	}

	public boolean getPerkEnabled(String perk) {
		return getData(perk).getBoolean("Enabled");
	}

	public boolean getPerkClearModifiers(String perk) {
		return getData(perk).getBoolean("ClearModifiers");
	}

	/**
	 * Gets the vote site file.
	 *
	 * @param perk the site name
	 * @return the vote site file
	 */
	public File getPerkFile(String perk) {
		File dFile = perkFilePath(perk);
		FileConfiguration data = YamlConfiguration.loadConfiguration(dFile);
		if (!dFile.exists()) {
			try {
				data.save(dFile);
			} catch (IOException e) {
				plugin.getLogger().severe(ChatColor.RED + "Could not create Perks/" + perk + ".yml!");

			}
		}
		return dFile;

	}

	private File perkFilePath(String perk) {
		return new File(plugin.getDataFolder() + File.separator + "Perks", perk + ".yml");
	}

	@SuppressWarnings("deprecation")
	public String getPerkInCoolDown(String perk) {
		return getData(perk).getString("Lang.PerkInCoolDown", Lang.getInstance().getPerkInCoolDown());
	}

	public ConfigurationSection getPerkItem(String perk) {
		return getData(perk).getConfigurationSection("Item");
	}

	@Deprecated
	public int getPerkItemData(String perk) {
		return getData(perk).getInt("Item.Data");
	}

	@Deprecated
	public String getPerkItemMaterial(String perk) {
		return getData(perk).getString("Item.Material", "STONE");
	}

	public int getPerkLimit(String perk) {
		return getData(perk).getInt("Limit");
	}

	@SuppressWarnings("deprecation")
	public String getPerkLimitReached(String perk) {
		return getData(perk).getString("Lang.PerkLimitReached", Lang.getInstance().getPerkLimitReached());
	}

	@SuppressWarnings("unchecked")
	public ArrayList<String> getPerkMCMMOSkills(String perk) {
		return (ArrayList<String>) getData(perk).getList("MCMMOSkills", new ArrayList<String>());
	}

	public ArrayList<String> getPerkDisabledWorlds(String perk) {
		return getPerkDisabledWorlds(perk, ignored -> {});
	}

	@SuppressWarnings("unchecked")
	public ArrayList<String> getPerkDisabledWorlds(String perk, Consumer<Boolean> invalidOverride) {
		FileConfiguration config = getData(perk);
		invalidOverride.accept(config.contains("DisabledWorlds") && !config.isList("DisabledWorlds"));
		return (ArrayList<String>) config.getList("DisabledWorlds", plugin.getConfigFile().getDisabledWorlds());
	}

	public String getPerkName(String perk) {
		String str = getData(perk).getString("Name");
		if (str != null) {
			return str;
		}
		return perk;
	}

	public double getPerkPercentIncrease(String perk) {
		return getData(perk).getDouble("PercentIncrease", -1);
	}

	public int getPerkPotionAmplifier(String perk, String potion) {
		return getData(perk).getInt("Potions." + potion + ".Amplifier");
	}

	public int getPerkPotionDuraton(String perk, String potion) {
		return durationSeconds(perk, "Potions." + potion + ".Duration", 0);
	}

	public int getPerkRequiredEnchantsLevel(String perk, String potion) {
		return getData(perk).getInt("RequiredEnchants." + potion);
	}

	public Set<String> getPerkRequiredEnchants(String perk) {
		try {
			Set<String> set = getData(perk).getConfigurationSection("RequiredEnchants").getKeys(false);
			if (set != null) {
				return set;
			}
			return new HashSet<String>();
		} catch (Exception ex) {
			return new HashSet<String>();
		}
	}

	public Set<String> getPerkPotions(String perk) {
		try {
			Set<String> set = getData(perk).getConfigurationSection("Potions").getKeys(false);
			if (set != null) {
				return set;
			}
			return new HashSet<String>();
		} catch (Exception ex) {
			return new HashSet<String>();
		}
	}

	public int getPerkPriority(String perk) {
		return getData(perk).getInt("Priority");
	}

	public String getPerkRewardsPath(String perk) {
		return "Rewards";
	}

	/**
	 * Gets the vote sites files.
	 *
	 * @return the vote sites files
	 */
	public ArrayList<String> getPerksFiles() {
		File folder = new File(plugin.getDataFolder() + File.separator + "Perks");
		String[] fileNames = folder.list();
		return ArrayUtils.convert(fileNames);
	}

	/**
	 * Gets the vote sites names.
	 *
	 * @return the vote sites names
	 */
	public ArrayList<String> getPerksNames() {
		return getPerksNames((name, reason) -> {});
	}

	public ArrayList<String> getPerksNames(BiConsumer<String, String> unloadedPerk) {
		ArrayList<String> perks = getPerksFiles();
		if (perks == null) {
			return new ArrayList<String>();
		}
		for (int i = 0; i < perks.size(); i++) {
			perks.set(i, perks.get(i).replace(".yml", ""));
		}
		for (int i = perks.size() - 1; i >= 0; i--) {
			String name = perks.get(i);
			if (name.equalsIgnoreCase("Example") || name.equalsIgnoreCase("null")) {
				perks.remove(i);
				continue;
			}
			String reason = readDisabledReason(name);
			if (reason != null) {
				unloadedPerk.accept(name, reason);
				perks.remove(i);
			}

		}

		return perks;
	}

	private String readDisabledReason(String name) {
		YamlConfiguration config = new YamlConfiguration();
		File file = perkFilePath(name);
		if (!file.exists()) {
			return getPerkEnabled(name) ? null : "disabled configuration";
		}
		try {
			config.load(file);
		} catch (InvalidConfigurationException e) {
			plugin.getLogger().log(java.util.logging.Level.WARNING, "Invalid YAML in perk " + name, e);
			return "invalid YAML; see server log";
		} catch (IOException e) {
			plugin.getLogger().log(java.util.logging.Level.WARNING, "Could not read perk " + name, e);
			return "unreadable configuration; see server log";
		}
		if (config.contains("Enabled") && !config.isBoolean("Enabled")) {
			return "invalid configuration: Enabled must be a boolean";
		}
		return config.getBoolean("Enabled") ? null : "disabled configuration";
	}

	public ArrayList<Material> getPerkSpecialBlocks(String perk) {
		@SuppressWarnings("unchecked")
		ArrayList<String> list = (ArrayList<String>) getData(perk).getList("Blocks");
		if (list == null) {
			list = new ArrayList<String>();
		}
		ArrayList<Material> blocks = new ArrayList<Material>();
		for (String str : list) {
			try {
				blocks.add(Material.valueOf(str));
			} catch (IllegalArgumentException unknown) {
				plugin.getLogger().warning(perk + ".yml Blocks: skipping unavailable material " + str);
			}
		}
		if (!list.isEmpty() && blocks.isEmpty()) {
			throw new IllegalArgumentException(perk + ".yml Blocks has no supported materials");
		}
		return blocks;

	}

	public ArrayList<EntityType> getPerkBlackListedMobs(String perk) {
		@SuppressWarnings("unchecked")
		ArrayList<String> list = (ArrayList<String>) getData(perk).getList("BlackListedMobs", new ArrayList<String>());
		ArrayList<EntityType> mobs = new ArrayList<EntityType>();
		for (String str : list) {
			mobs.add(EntityType.valueOf(str));
		}
		return mobs;
	}

	public ArrayList<ItemStack> getPerkSpecialDrops(String perk) {
		@SuppressWarnings("unchecked")
		ArrayList<String> list = (ArrayList<String>) getData(perk).getList("SpecialDrops");
		if (list == null) {
			list = new ArrayList<String>();
		}
		ArrayList<ItemStack> items = new ArrayList<ItemStack>();
		for (String str : list) {
			items.add(new ItemStack(Material.valueOf(str)));
		}
		return items;
	}

	public ArrayList<Material> getPerkWhiteListedTools(String perk) {
		@SuppressWarnings("unchecked")
		ArrayList<String> list = (ArrayList<String>) getData(perk).getList("WhitelistedTools");
		if (list == null) {
			list = new ArrayList<String>();
		}
		ArrayList<Material> items = new ArrayList<Material>();
		for (String str : list) {
			if ("HOES".equals(str)) {
				// Resolve at load time without linking materials absent on older servers.
				for (Material material : Material.values()) {
					String name = material.name();
					if (name.endsWith("_HOE") && !name.startsWith("LEGACY_")) items.add(material);
				}
			} else {
				items.add(Material.valueOf(str));
			}
		}
		return items;
	}

	public ArrayList<Material> getPerkWhiteListedBlocks(String perk) {
		@SuppressWarnings("unchecked")
		ArrayList<String> list = (ArrayList<String>) getData(perk).getList("WhitelistedBlocks");
		if (list == null) {
			list = new ArrayList<String>();
		}
		ArrayList<Material> items = new ArrayList<Material>();
		for (String str : list) {
			items.add(Material.valueOf(str));
		}
		return items;
	}

	public ArrayList<Material> getPerkBlackListedBlocks(String perk) {
		@SuppressWarnings("unchecked")
		ArrayList<String> list = (ArrayList<String>) getData(perk).getList("BlacklistedBlocks");
		if (list == null) {
			list = new ArrayList<String>();
		}
		ArrayList<Material> items = new ArrayList<Material>();
		for (String str : list) {
			items.add(Material.valueOf(str));
		}
		return items;
	}

	public int getPerkTimeLasts(String perk) {
		return durationSeconds(perk, "TimeLasts", 0);
	}

	public PerkSystemType getPerkType(String perk) {
		String type = getData(perk).getString("PerkType", "");
		if (type.isEmpty()) {
			return plugin.getPerkSystemType();
		}
		if ("TOWNY".equalsIgnoreCase(type) && Bukkit.getPluginManager().getPlugin("Towny") == null) {
			plugin.getLogger().severe("*** MCPerks WARNING *** " + perk
					+ " requires Towny, which is missing. Its explicit TOWNY scope cannot be applied.");
			throw new IllegalArgumentException("Towny required for explicit TOWNY scope in " + perk);
		}
		return PerkSystemType.getType(type);
	}

	public String getAudiencePermission(String perk) {
		FileConfiguration data = getData(perk);
		if ("PERMISSION".equalsIgnoreCase(data.getString("PerkType", ""))) {
			return data.getString("PerkTypePermission", "").trim();
		}
		return plugin.getConfigFile().getData().getString("PerkSystemTypePermission", "").trim();
	}

	/**
	 * Rename vote site.
	 *
	 * @param perk    the site name
	 * @param newName the new name
	 * @return true, if successful
	 */
	public boolean renamePerk(String perk, String newName) {
		return getPerkFile(perk)
				.renameTo(new File(plugin.getDataFolder() + File.separator + "Perks", newName + ".yml"));
	}

	/**
	 * Save data.
	 * 
	 * @param dFile dFile
	 * @param data  data
	 */
	public void saveData(File dFile, FileConfiguration data) {
		try {
			data.save(dFile);
		} catch (IOException e) {
			Bukkit.getServer().getLogger().severe(ChatColor.RED + "Could not save " + dFile.getName());
		}
	}

	/**
	 * Sets the.
	 *
	 * @param perk  the site name
	 * @param path  the path
	 * @param value the value
	 */
	public void set(String perk, String path, Object value) {
		// String playerName = user.getPlayerName();
		File dFile = getPerkFile(perk);
		FileConfiguration data = YamlConfiguration.loadConfiguration(dFile);
		data.set(path, value);
		saveData(dFile, data);
	}

	public void setPerkCoolDown(String perk, int value) {
		set(perk, "CoolDown", value);
	}

	public void setPerkEnabled(String perk, boolean value) {
		set(perk, "Enabled", value);
	}

	public void setPerkLimit(String perk, int value) {
		set(perk, "Limit", value);
	}

	public void setPerkPercentIncrease(String perk, int value) {
		set(perk, "PercentIncrease", value);
	}

	public void setPerkPriority(String perk, int value) {
		set(perk, "Priority", value);
	}

	public void setPerkTimeLasts(String perk, int value) {
		set(perk, "TimeLasts", value);
	}

	/**
	 * Sets the up.
	 *
	 * @param perk the new up
	 */
	public void setup(String perk) {
		if (!plugin.getDataFolder().exists()) {
			plugin.getDataFolder().mkdir();
		}

		File dFile = new File(plugin.getDataFolder() + File.separator + "Perks", perk + ".yml");
		FileConfiguration data = YamlConfiguration.loadConfiguration(dFile);
		if (!dFile.exists()) {
			try {
				data.save(dFile);
				if (perk.equalsIgnoreCase("ExamplePerk")) {
					plugin.saveResource("Perks" + File.separator + "ExamplePerk.yml", true);
				}
			} catch (IOException e) {
				plugin.getLogger().severe(ChatColor.RED + "Could not create Perks/" + perk + ".yml!");
			}
		}
	}

	public double getFlySpeed(String perk) {
		return getData(perk).getDouble("FlySpeed", 1);
	}

	public double getMoveSpeed(String perk) {
		return getData(perk).getDouble("MoveSpeed", 1);
	}

	public int getPerkServerWideCoolDown(String perk) {
		return durationSeconds(perk, "GlobalCoolDown", 0);
	}

}
