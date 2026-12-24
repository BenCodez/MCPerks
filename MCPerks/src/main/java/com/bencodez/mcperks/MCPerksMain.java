package com.bencodez.mcperks;

import java.sql.Timestamp;
import com.bencodez.mcperks.configs.PerkDuration;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.HashMap;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicBoolean;

import org.bukkit.Bukkit;
import org.bukkit.OfflinePlayer;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.event.HandlerList;
import org.bukkit.plugin.PluginManager;

import com.bencodez.advancedcore.AdvancedCorePlugin;
import com.bencodez.advancedcore.api.command.CommandHandler;
import com.bencodez.advancedcore.api.inventory.BInventory.ClickEvent;
import com.bencodez.advancedcore.api.inventory.editgui.EditGUIButton;
import com.bencodez.advancedcore.api.inventory.editgui.valuetypes.EditGUIValueInventory;
import com.bencodez.advancedcore.api.javascript.JavascriptPlaceholderRequest;
import com.bencodez.advancedcore.api.messages.PlaceholderUtils;
import com.bencodez.advancedcore.api.misc.MiscUtils;
import com.bencodez.advancedcore.api.placeholder.PlaceHolder;
import com.bencodez.advancedcore.api.rewards.Reward;
import com.bencodez.advancedcore.api.rewards.RewardEditData;
import com.bencodez.advancedcore.api.rewards.injected.RewardInjectInt;
import com.bencodez.advancedcore.api.user.AdvancedCoreUser;
import com.bencodez.mcperks.commands.CommandLoader;
import com.bencodez.mcperks.commands.executers.CommandMCPerks;
import com.bencodez.mcperks.commands.tabcompleter.MCPerksTabCompleter;
import com.bencodez.mcperks.configs.Config;
import com.bencodez.mcperks.configs.Lang;
import com.bencodez.mcperks.data.ServerData;
import com.bencodez.mcperks.listeners.AutoBlockRefillListener;
import com.bencodez.mcperks.listeners.EffectListeners;
import com.bencodez.mcperks.listeners.RightClickHarvest;
import com.bencodez.mcperks.listeners.compatability.McMMOEvents;
import com.bencodez.mcperks.listeners.compatability.RoseStackerListener;
import com.bencodez.mcperks.perk.EffectHandler;
import com.bencodez.mcperks.perk.Perk;
import com.bencodez.mcperks.perk.PerkHandler;
import com.bencodez.mcperks.perk.PerkSystemType;
import com.bencodez.mcperks.placeholder.MCPerksExpansion;
import com.bencodez.mcperks.rewardedit.MCPerksRewardEditActivations;
import com.bencodez.mcperks.scheduling.OwnerTasks;
import com.bencodez.mcperks.userapi.MCPerksUser;
import com.bencodez.mcperks.userapi.UserManager;
import com.bencodez.mcperks.version.Only121VersionHandle;
import com.bencodez.mcperks.version.Post123VersionHandle;
import com.bencodez.mcperks.version.Pre121VersionHandle;
import com.bencodez.mcperks.version.VersionHandle;
import com.bencodez.simpleapi.array.ArrayUtils;
import com.bencodez.simpleapi.metrics.BStatsMetrics;
import com.bencodez.simpleapi.nms.NMSManager;
import com.bencodez.simpleapi.updater.Updater;

import lombok.Getter;
import lombok.Setter;

// TODO: Auto-generated Javadoc
/**
 * The Class Main.
 */
public class MCPerksMain extends AdvancedCorePlugin {

	/** The plugin. */
	public static MCPerksMain plugin;

	/** The mh. */
	@Getter
	private PerkHandler perkHandler;

	@Getter
	private EffectHandler effectHandler;

	@Getter
	@Setter
	private ArrayList<CommandHandler> commands;

	@Getter
	private HashMap<String, Boolean> flyingUUIDs;

	@Getter
	private ArrayList<PlaceHolder<com.bencodez.mcperks.userapi.MCPerksUser>> placeholders = new ArrayList<PlaceHolder<com.bencodez.mcperks.userapi.MCPerksUser>>();

	@Getter
	private ServerData mcperksServerData;

	@Getter
	private Config configFile;

	@Getter
	private UserManager mcperksUserManager;

	@Getter
	private CommandLoader commandLoader;

	@Getter
	private VersionHandle versionHandle;

	public void addPlacehlder(PlaceHolder<com.bencodez.mcperks.userapi.MCPerksUser> placeholder) {
		placeholders.add(placeholder);
	}

	@Getter
	private PerkSystemType perkSystemType;

	public void broadcast(String msg) {
		MiscUtils.getInstance().broadcast(msg);
	}

	/**
	 * Gets the main.
	 *
	 * @return the main
	 */
	public MCPerksMain getMain() {
		return this;
	}

	private volatile java.util.List<Runnable> beforeReload = java.util.List.of();
	private volatile java.util.List<Runnable> afterReload = java.util.List.of();

	public void loadListeners() {
		OwnerTasks.initialize(this);
		List<Runnable> before = new java.util.concurrent.CopyOnWriteArrayList<Runnable>();
		List<Runnable> after = new java.util.concurrent.CopyOnWriteArrayList<Runnable>();
		beforeReload = before;
		afterReload = after;
		EffectListeners effects = new EffectListeners(this);
		PluginManager pm = getServer().getPluginManager();

		pm.registerEvents(effects, this);
		if (Bukkit.getPluginManager().getPlugin("mcMMO") != null) {
			plugin.debug("Loading mcMMO support");
			pm.registerEvents(new McMMOEvents(this), this);
		}
		AutoBlockRefillListener refill = new AutoBlockRefillListener(this);
		before.add(refill::reload);
		pm.registerEvents(refill, this);

		before.add(effects::beginVeinReload);
		after.add(effects::endVeinReload);
		if (Bukkit.getPluginManager().getPlugin("RoseStacker") != null) {
			plugin.debug("Loading RoseStacker support");
			pm.registerEvents(new RoseStackerListener(this), this);
		}

		RightClickHarvest harvest = new RightClickHarvest(this);
		before.add(harvest::invalidate);
		effects.attachHarvest(harvest);
		pm.registerEvents(harvest, this);
	}

	/*
	 * (non-Javadoc)
	 * 
	 * @see org.bukkit.plugin.java.JavaPlugin#onDisable()
	 */
	@Override
	public void onUnLoad() {
		beforeReload.forEach(Runnable::run);
		try {
			if (effectHandler != null) effectHandler.shutdownModifiers();
		} finally {
			OwnerTasks.shutdown(this);
		}
		getPerkHandler().clearQueue();
		for (Perk perk : getPerkHandler().getActivePerks()) {
			try {
				if (perk.isActive()) getMcperksServerData().saveOfflinePerk(perk);
			} catch (RuntimeException failure) {
				getLogger().log(java.util.logging.Level.SEVERE, "Unable to save " + perk.getPerk(), failure);
			}
		}
		if (!getPerkHandler().getActivePerks().isEmpty()) {
			getMcperksServerData().saveData();
		} else if (getMcperksServerData() != null) {
			getMcperksServerData().flushRestoreSave();
		}
		for (Perk perk : getPerkHandler().getActivePerks()) {
			try {
				perk.suspendForRestart();
			} catch (RuntimeException failure) {
				getLogger().log(java.util.logging.Level.WARNING, "Unable to clean up " + perk.getPerk(), failure);
			}
		}
		HandlerList.unregisterAll(plugin);
		plugin = null;
	}

	@Override
	public void onPostLoad() {
		loadListeners();
		perkHandler = new PerkHandler(this);
		effectHandler = new EffectHandler(this);

		commandLoader = new CommandLoader(this);
		commandLoader.loadCommands();

		getCommand("mcperks").setExecutor(new CommandMCPerks());
		getCommand("mcperks").setTabCompleter(new MCPerksTabCompleter());

		loadPlaceholders();

		new BStatsMetrics(this, 40);

		loadInjectedRewards();
		if (NMSManager.getInstance().isVersion("1.13", "1.14", "1.15", "1.16", "1.17", "1.18", "1.19", "1.20")) {
			versionHandle = new Pre121VersionHandle();
		} else if (NMSManager.getInstance().isVersion("1.21.1")) {
			versionHandle = new Only121VersionHandle();
		} else {
			versionHandle = new Post123VersionHandle();
		}

		scanningRestores = true;
		getBukkitScheduler().runTask(this, () -> {
			try {
				restoreOfflinePerks();
			} finally {
				scanningRestores = false;
				if (isEnabled()) getPerkHandler().checkQue();
			}
		});

		getJavascriptEngineRequests().add(new JavascriptPlaceholderRequest("MCPerks") {

			@Override
			public Object getObject(OfflinePlayer player) {
				return this;
			}
		});

		getJavascriptEngineRequests().add(new JavascriptPlaceholderRequest("MCPerksUser") {

			@Override
			public Object getObject(OfflinePlayer player) {
				return getMcperksUserManager().getMCPerksUser(player);
			}
		});

		for (Player player : Bukkit.getOnlinePlayers()) {
			OwnerTasks.run(this, player, () -> effectHandler.reconcileModifiers(player), () -> {});
		}

		Bukkit.getScheduler().runTaskLaterAsynchronously(plugin, new Runnable() {

			@Override
			public void run() {
				Updater updater = new Updater(plugin, 27898, false);
				if (updater.getResult().equals(Updater.UpdateResult.UPDATE_AVAILABLE)) {
					plugin.getLogger().info("Found an update available! Your version: "
							+ plugin.getDescription().getVersion() + " New Version: " + updater.getVersion());
				}
			}
		}, 10l);
	}

	/*
	 * (non-Javadoc)
	 * 
	 * @see org.bukkit.plugin.java.JavaPlugin#onEnable()
	 */
	@Override
	public void onPreLoad() {
		plugin = this;
		flyingUUIDs = new HashMap<String, Boolean>();
		setupFiles();

		mcperksUserManager = new UserManager(this);
		mcperksUserManager.addCachingKeys();
		updateHook();
	}

	public void loadInjectedRewards() {
		if (Bukkit.getPluginManager().getPlugin("VotingPlugin") != null) {
			// add failsafe
			try {
				Bukkit.getScheduler().runTaskAsynchronously(plugin, new Runnable() {

					@Override
					public void run() {
						VotingPluginHook.getInstance().loadRewards();
						getLogger().info("VotingPlugin hook loaded");
					}
				});
			} catch (Exception e) {
				e.printStackTrace();
			}
		}

		plugin.getRewardHandler().addInjectedReward(new RewardInjectInt("Activations") {

			@Override
			public String onRewardRequest(Reward reward, AdvancedCoreUser user, int value,
					HashMap<String, String> placeholders) {
				getMcperksUserManager().getMCPerksUser(user.getPlayerName()).addActivation(value);
				return null;
			}
		}.addEditButton(new EditGUIButton(new EditGUIValueInventory("Activations") {

			@Override
			public void openInventory(ClickEvent event) {
				RewardEditData reward = (RewardEditData) getInv().getData("Reward");
				new MCPerksRewardEditActivations() {

					@Override
					public void setVal(String key, Object value) {
						RewardEditData reward = (RewardEditData) getInv().getData("Reward");
						reward.setValue(getKey(), value);
						plugin.reloadAdvancedCore(false);
					}
				}.open(event.getPlayer(), reward);
			}
		})));

		for (final String perk : MCPerksMain.plugin.getPerkHandler().getLoadedPerks().keySet()) {
			plugin.getRewardHandler().addInjectedReward(new RewardInjectInt("PerkActivations." + perk) {

				@Override
				public String onRewardRequest(Reward reward, AdvancedCoreUser user, int value,
						HashMap<String, String> placeholders) {
					getMcperksUserManager().getMCPerksUser(user.getPlayerName()).addActivation(perk, value);
					return null;
				}
			});
		}
	}

	public void loadPlaceholders() {
		if (Bukkit.getPluginManager().getPlugin("PlaceholderAPI") != null) {
			new MCPerksExpansion(this).register();
			getLogger().info("Loading PlaceholderAPI expansion");
		}
		addPlacehlder(new PlaceHolder<com.bencodez.mcperks.userapi.MCPerksUser>("ActivePerks") {

			@Override
			public String placeholderRequest(com.bencodez.mcperks.userapi.MCPerksUser user, String identifier) {
				ArrayList<String> list = new ArrayList<String>();
				for (Perk p : plugin.getPerkHandler().getActivePerks()) {
					if (p.getActivater().getUUID().equalsIgnoreCase(user.getUUID())) {
						list.add(p.getName());
					} else if (p.getEffectedPlayers().contains(user.getUUID())) {
						list.add(p.getName());
					}

				}
				return ArrayUtils.makeStringList(list);
			}
		});

		addPlacehlder(new PlaceHolder<com.bencodez.mcperks.userapi.MCPerksUser>("CurrentActivePerks") {

			@Override
			public String placeholderRequest(com.bencodez.mcperks.userapi.MCPerksUser user, String identifier) {
				return "" + user.getActivePerks();
			}
		});

		addPlacehlder(new PlaceHolder<com.bencodez.mcperks.userapi.MCPerksUser>("activations") {

			@Override
			public String placeholderRequest(com.bencodez.mcperks.userapi.MCPerksUser user, String identifier) {
				return "" + user.getActivations();
			}
		});

		addPlacehlder(new PlaceHolder<com.bencodez.mcperks.userapi.MCPerksUser>("perklimit") {

			@Override
			public String placeholderRequest(com.bencodez.mcperks.userapi.MCPerksUser user, String identifier) {
				return "" + user.getPerkLimit();
			}
		});

		addPlacehlder(new PlaceHolder<com.bencodez.mcperks.userapi.MCPerksUser>("usebossbar") {

			@Override
			public String placeholderRequest(com.bencodez.mcperks.userapi.MCPerksUser user, String identifier) {
				return "" + user.isUseBossBar();
			}
		});

		for (String perk : MCPerksMain.plugin.getPerkHandler().getLoadedPerks().keySet()) {
			addPlacehlder(new PlaceHolder<com.bencodez.mcperks.userapi.MCPerksUser>("activations_" + perk) {

				@Override
				public String placeholderRequest(com.bencodez.mcperks.userapi.MCPerksUser user, String identifier) {
					return "" + user.getActivations(perk);
				}
			});
			addPlacehlder(new PlaceHolder<com.bencodez.mcperks.userapi.MCPerksUser>("cooldown_" + perk) {

				@Override
				public String placeholderRequest(com.bencodez.mcperks.userapi.MCPerksUser user, String identifier) {
					long coolDownTime = user.getPerkCoolDown(plugin.getPerkHandler().getPerk(perk));
					if (coolDownTime < mcperksServerData.getData().getLong(perk + ".CoolDown", 0)) {
						coolDownTime = mcperksServerData.getData().getLong(perk + ".CoolDown");
					}
					long cooldown = coolDownTime - Calendar.getInstance().getTime().getTime();
					return cooldown <= 0 ? "Cooldown ended" : PerkDuration.display(cooldown);
				}
			});

			addPlacehlder(new PlaceHolder<com.bencodez.mcperks.userapi.MCPerksUser>("perkcooldown_" + perk) {

				@Override
				public String placeholderRequest(com.bencodez.mcperks.userapi.MCPerksUser user, String identifier) {
					return PerkDuration.display(plugin.getPerkHandler().getPerk(perk).getCoolDown() * 1000L);
				}
			});

			addPlacehlder(new PlaceHolder<com.bencodez.mcperks.userapi.MCPerksUser>("timeleft_" + perk) {

				@Override
				public String placeholderRequest(com.bencodez.mcperks.userapi.MCPerksUser user, String identifier) {
					Perk pe = plugin.getPerkHandler().getPerk(perk);
					long left = pe.getExperation(user) - Calendar.getInstance().getTime().getTime();
					return pe.isLastForever() ? "Forever" : PerkDuration.display(left);
				}
			});

			addPlacehlder(new PlaceHolder<com.bencodez.mcperks.userapi.MCPerksUser>("status_" + perk) {

				@Override
				public String placeholderRequest(com.bencodez.mcperks.userapi.MCPerksUser user, String identifier) {
					String perkName = perk;
					for (Perk perk : getPerkHandler().getActivePerks()) {
						if (perk.getPerk().equalsIgnoreCase(perkName)) {
							if (perk.getActivater().getPlayerName().equalsIgnoreCase(user.getPlayerName())
									|| perk.getEffectedPlayers().contains(user.getUUID())) {
								return Lang.getInstance().getPerkActivePlaceholder();
							}
						}
					}
					return Lang.getInstance().getPerkInactivePlaceholder();
				}
			});

			addPlacehlder(new PlaceHolder<com.bencodez.mcperks.userapi.MCPerksUser>("activator_" + perk) {

				@Override
				public String placeholderRequest(com.bencodez.mcperks.userapi.MCPerksUser user, String identifier) {
					String perkName = perk;
					for (Perk perk : getPerkHandler().getActivePerks()) {
						if (perk.getPerk().equalsIgnoreCase(perkName)) {
							return perk.getActivater().getPlayerName();
						}
					}
					return "";
				}
			});
		}
	}

	public String placeHolder(Player p, String identifier) {
		return placeHolder(p, identifier);

	}

	public String placeHolder(OfflinePlayer p, String identifier) {
		identifier = PlaceholderUtils.replaceJavascript(p, identifier);
		com.bencodez.mcperks.userapi.MCPerksUser user = getMcperksUserManager().getMCPerksUser(p);

		for (PlaceHolder<com.bencodez.mcperks.userapi.MCPerksUser> placeholder : placeholders) {
			if (placeholder.matches(identifier)) {
				return placeholder.placeholderRequest(user, identifier);
			}
		}

		return identifier;

	}

	@Override
	public void reload() {
		List<Runnable> finish = afterReload;
		beforeReload.forEach(Runnable::run);
		try {
			reloadConfiguration();
		} finally {
			finish.forEach(Runnable::run);
		}
	}

	private void reloadConfiguration() {
		configFile.reloadData();
		perkSystemType = configFile.getPerkSystemType();
		Lang.getInstance().reloadData();
		mcperksServerData.reloadData();
		getPerkHandler().reload();
		commandLoader.loadTabComplete();
		updateHook();
		getMcperksUserManager().holdPreferences(Bukkit.getOnlinePlayers());
		reloadAdvancedCoreAsync(true).whenComplete((ignored, failure) -> {
			if (failure != null) {
				getLogger().warning("User storage reload did not complete: " + failure.getMessage());
				return;
			}
			if (!isEnabled()) return;
			// The reload emptied the user cache. Fill it again before listeners need it on the server thread.
			for (Player player : Bukkit.getOnlinePlayers()) {
				getMcperksUserManager().getMCPerksUser(player).cache();
			}
		});
	}

	/**
	 * Setup files.
	 */
	private void setupFiles() {
		configFile = new Config(this);
		configFile.setup();
		Lang.getInstance().setup(this);
		perkSystemType = configFile.getPerkSystemType();
		mcperksServerData = new ServerData(this);
	}

	@SuppressWarnings("deprecation")
	public void updateHook() {
		setConfigData(configFile.getData());
		getOptions().setFormatNoPerms(Lang.getInstance().getNoPermission());
	}

	private final java.util.Map<String, Long> restoring = new java.util.concurrent.ConcurrentHashMap<>();
	private volatile boolean scanningRestores;

	public boolean hasPendingRestores() {
		if (scanningRestores && getMcperksServerData().getData().isConfigurationSection("OfflinePerk")) return true;
		long now = System.currentTimeMillis();
		for (long deadline : restoring.values()) {
			if (PerkDuration.remainingSeconds(deadline, now) != 0) return true;
		}
		return false;
	}

	private void finishRestore(String path, PerkHandler owner) {
		restoring.remove(path);
		// A failed or expired lookup may never produce a deactivation event.
		if (!scanningRestores && isEnabled() && owner == getPerkHandler() && !hasPendingRestores()) {
			owner.checkQue();
		}
	}

	// A later activation retries failed lookups without replacing the purchased grant.
	public void retryOfflinePerk(String uuid, String name) {
		if (!isEnabled() || restoring.containsKey("OfflinePerk." + uuid + "." + name)) return;
		getBukkitScheduler().runTask(this, () -> {
			if (!isEnabled()) return;
			// A failed lookup may already have released the queue to another grant.
			// Keep the original saved for the next attempt if the slot is in use.
			if (getConfigFile().getPerkQue()
					&& (!getPerkHandler().getActivePerks().isEmpty() || hasPendingRestores())) return;
			long deadline = getMcperksServerData().getData().getLong("OfflinePerk." + uuid + "." + name + ".Experiaton");
			if (PerkDuration.remainingSeconds(deadline, System.currentTimeMillis()) != 0) {
				restoreOfflinePerk(uuid, name, deadline);
			}
		});
	}

	private void restoreOfflinePerk(String uuid, String name, long deadline) {
		String path = "OfflinePerk." + uuid + "." + name;
		PerkHandler owner = getPerkHandler();
		if (restoring.putIfAbsent(path, deadline) != null) return;
		try {
			// A UUID alone may need a storage lookup. AdvancedCore returns the
			// resolved user to the server scheduler without blocking startup.
			getUserManager().getUserAsync(UUID.fromString(uuid), resolved -> {
				try {
					if (!isEnabled() || owner != getPerkHandler()) return;
					FileConfiguration current = getMcperksServerData().getData();
					if (current.getLong(path + ".Experiaton") != deadline) return;
					Perk definition = owner.getPerk(name);
					if (definition == null) return;
					int remaining = PerkDuration.remainingSeconds(deadline, System.currentTimeMillis());
					if (remaining != 0) {
						MCPerksUser user = new MCPerksUser(this, resolved);
						// Once dispatch starts a partial failure may already have issued rewards.
						AtomicBoolean dispatched = new AtomicBoolean();
						try {
							owner.activePerk(definition, user, remaining, new Timestamp(deadline), () -> dispatched.set(true));
						} catch (RuntimeException failure) {
							if (!dispatched.get()) throw failure;
							getLogger().log(java.util.logging.Level.WARNING, "Partial restore of " + name, failure);
						}
					}
					current.set(path, null);
					ConfigurationSection records = current.getConfigurationSection("OfflinePerk." + uuid);
					if (records != null && records.getKeys(false).isEmpty()) current.set("OfflinePerk." + uuid, null);
					ConfigurationSection root = current.getConfigurationSection("OfflinePerk");
					if (root != null && root.getKeys(false).isEmpty()) current.set("OfflinePerk", null);
					getMcperksServerData().queueRestoreSave();
				} catch (RuntimeException failure) {
					getLogger().log(java.util.logging.Level.WARNING, "Unable to restore perk " + name, failure);
				} finally {
					finishRestore(path, owner);
				}
			}, failure -> {
				finishRestore(path, owner);
				getLogger().log(java.util.logging.Level.WARNING, "Unable to resolve owner for " + name, failure);
			});
		} catch (RuntimeException failure) {
			finishRestore(path, owner);
			getLogger().log(java.util.logging.Level.WARNING, "Unable to restore perk " + name, failure);
		}
	}

	private void restoreOfflinePerks() {
		if (!isEnabled()) return;
		FileConfiguration data = getMcperksServerData().getData();
		ConfigurationSection saved = data.getConfigurationSection("OfflinePerk");
		if (saved == null) return;
		for (String uuid : saved.getKeys(false)) {
			ConfigurationSection entries = saved.getConfigurationSection(uuid);
			if (entries == null) continue;
			for (String name : entries.getKeys(false)) {
				// Preserve the original on-disk spelling and absolute millisecond deadline.
				long deadline = entries.getLong(name + ".Experiaton");
				int seconds = PerkDuration.remainingSeconds(deadline, System.currentTimeMillis());
				if (seconds == 0) {
					entries.set(name, null);
					continue;
				}
				if (getPerkHandler().getPerk(name) == null) continue;
				restoreOfflinePerk(uuid, name, deadline);
			}
			if (entries.getKeys(false).isEmpty()) saved.set(uuid, null);
		}
		if (saved.getKeys(false).isEmpty()) data.set("OfflinePerk", null);
		getMcperksServerData().queueRestoreSave();
	}
}
