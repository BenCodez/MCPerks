/*
 *
 */
package com.bencodez.mcperks.perk;

import java.io.File;
import java.io.IOException;
import java.net.URL;
import java.security.CodeSource;
import java.sql.Timestamp;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.LinkedList;
import java.util.List;
import java.util.ListIterator;
import java.util.Map;
import java.util.Map.Entry;
import java.util.Timer;
import java.util.TimerTask;
import java.util.TreeMap;
import java.util.UUID;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

import org.bukkit.Bukkit;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.entity.Player;

import com.bencodez.advancedcore.api.messages.PlaceholderUtils;
import com.bencodez.advancedcore.api.misc.effects.BossBar;
import com.bencodez.advancedcore.api.rewards.RewardBuilder;
import com.bencodez.advancedcore.api.user.AdvancedCoreUser;
import com.bencodez.advancedcore.api.user.UserDataFetchMode;
import com.bencodez.advancedcore.logger.Logger;
import com.bencodez.mcperks.MCPerksMain;
import com.bencodez.mcperks.configs.ConfigPerks;
import com.bencodez.mcperks.configs.PerkDuration;
import com.bencodez.mcperks.configs.Lang;
import com.bencodez.mcperks.effects.RepairEffect;
import com.bencodez.mcperks.userapi.MCPerksUser;
import com.bencodez.simpleapi.array.ArrayUtils;
import com.massivecraft.factions.entity.MPlayer;
import com.palmergames.bukkit.towny.Towny;
import com.palmergames.bukkit.towny.object.Resident;

import lombok.Getter;

// TODO: Auto-generated Javadoc
/**
 * The Class ModuleHandler.
 */
public class PerkHandler {

	/** The loaded perks. */
	private volatile Map<String, Perk> loadedPerks = new HashMap<String, Perk>();

	private final Map<String, String> unloadedPerks = new HashMap<>();

	public Map<String, String> getUnloadedPerks() {
		return Map.copyOf(unloadedPerks);
	}

	/** The main. */
	private MCPerksMain plugin;

	private Timer timer = new Timer();

	public volatile Map<Integer, Perk> invPerks = new HashMap<Integer, Perk>();

	public HashMap<MCPerksUser, Perk> que = new java.util.LinkedHashMap<>();

	@Getter
	private CopyOnWriteArrayList<Perk> activePerks = new CopyOnWriteArrayList<Perk>();

	// A Commands effect can synchronously invoke the same perk before accounting finishes.
	final java.util.Set<String> activating = new java.util.HashSet<>();

	private Logger activationLog;

	private String barTitle(Perk grant, long remaining) {
		HashMap<String, String> values = new HashMap<>();
		values.put("perk", grant.getName());
		values.put("seconds", Long.toString(remaining));
		values.put("minutes", Long.toString(remaining / 60));
		values.put("hours", Long.toString(remaining / 3600));
		return PlaceholderUtils.replacePlaceHolder(plugin.getConfigFile().getBossBarMessage(), values);
	}

	// Keep only one pending update per grant, even for multi-day perks.
	private void scheduleBarUpdate(Perk grant, BossBar bar, int length) {
		plugin.getBukkitScheduler().runTaskLater(plugin, () -> {
			if (!plugin.isEnabled() || !grant.isActive() || grant.getBossBar() != bar) return;
			long remaining = grant.getActiveDeadline() - System.currentTimeMillis();
			if (remaining <= 0) {
				bar.hide();
				return;
			}
			bar.setTitle(barTitle(grant, (remaining + 999) / 1000));
			bar.setProgress(Math.min(1.0, remaining / (length * 1000.0)));
			scheduleBarUpdate(grant, bar, length);
		}, 1, java.util.concurrent.TimeUnit.SECONDS);
	}

	public PerkHandler(MCPerksMain plugin) {
		this.plugin = plugin;
		if (plugin.getConfigFile().getLoadDefaultPerks()) {
			try {
				copyPerks();
			} catch (IOException e) {
				plugin.getLogger().info("Failed to copy default perks");
				e.printStackTrace();
			}
		}
		loadEnabledPerks(true);
		if (plugin.getConfigFile().getLogActivation()) {
			activationLog = new Logger(plugin, new File(plugin.getDataFolder(), "ActivationLog.txt"));
		}
	}

	public void activePerk(Perk perk, MCPerksUser user, int length, Timestamp timestamp) {
		activePerk(perk, user, length, timestamp, () -> {});
	}

	public void activePerk(Perk perk, MCPerksUser user, int length, Timestamp timestamp, Runnable granted) {
		if (timestamp == null && perk.rejectPendingRestore(user)) return;
		final Perk clone = perk.clone();
		clone.setActivater(user);
		clone.getEffectedPlayers().clear();
		// A positive length supplied by an admin belongs to this grant only.
		if (timestamp != null) {
			length = resumeGrant(clone, timestamp.getTime(), System.currentTimeMillis());
			if (length == 0) return;
		} else if (length > 0) {
			clone.setTime(length);
		}
		ArrayList<Integer> times = new ArrayList<Integer>();
		if (clone.getTime() > 0) {
			for (Object raw : ConfigPerks.getInstance().getCountDownTimes(perk.getPerk())) {
				if (raw == null) continue;
				try {
					int remaining = PerkDuration.seconds(raw);
					if (remaining > 0 && remaining < length && !times.contains(length - remaining)) {
						times.add(length - remaining);
					}
				} catch (IllegalArgumentException | ArithmeticException invalid) {
					plugin.getLogger().warning(perk.getPerk() + ": invalid CountDownTimes entry " + raw);
				}
			}
		}
		HashMap<String, String> placeholders = new HashMap<String, String>();
		placeholders.put("perk", perk.getName());
		String msg = Lang.getInstance().getCountDownTimer();

		PerkSystemType perkType = clone.getPerkType();

		plugin.debug("Activating perk " + clone.getPerk() + " using " + perkType.toString());

		if (perkType.equals(PerkSystemType.PLAYER)) {
			clone.addEffectedPlayer(user.getUUID());
		} else if (perkType.equals(PerkSystemType.ALL)) {
			for (Player player : Bukkit.getOnlinePlayers()) {
				clone.addEffectedPlayer(player.getUniqueId().toString());
			}

		} else if (perkType.equals(PerkSystemType.TOWNY)) {
			try {
				@SuppressWarnings("deprecation")
				Resident res = Towny.plugin.getTownyUniverse().getResident(user.getPlayerName());
				if (res.hasTown()) {
					for (Resident r : res.getTown().getResidents()) {
						clone.addEffectedPlayer(plugin.getUserManager().getUser(r.getName()).getUUID());
					}
				} else {
					clone.addEffectedPlayer(user.getUUID());

				}
			} catch (Exception e) {
				e.printStackTrace();
			}

		} else if (perkType.equals(PerkSystemType.FACTIONS)) {
			try {
				MPlayer mplayer = MPlayer.get(user.getUUID());
				if (mplayer.hasFaction()) {
					for (MPlayer p : mplayer.getFaction().getMPlayers()) {
						clone.addEffectedPlayer(p.getUuid().toString());
					}

				} else {
					clone.addEffectedPlayer(user.getUUID());

				}
			} catch (Exception e) {
				e.printStackTrace();
			}

		} else if (perkType.equals(PerkSystemType.PERMISSION)) {
			for (Player player : Bukkit.getOnlinePlayers()) {
				if (player.hasPermission(clone.getAudiencePermission())) {
					clone.addEffectedPlayer(player.getUniqueId().toString());
				}
			}
		}

		if (clone.isOnlyGiveOnce()) {
			List<String> original = clone.getEffectedPlayers();
			if (timestamp != null) {
				String path = "OfflinePerk." + user.getUUID() + "." + clone.getPerk() + ".Recipients";
				FileConfiguration data = plugin.getMcperksServerData().getData();
				if (data.isList(path)) original = new ArrayList<>(data.getStringList(path));
			}
			clone.restoreRecipients(original);
			if (timestamp != null) clone.deferOfflineCommands();
		}

		// countdown effects
		if (clone.getTime() > 0) {
			for (Integer time : times) {
				timer.schedule(new TimerTask() {

					@Override
					public void run() {
						if (!clone.isActive()) {
							cancel();
							return;
						}
						placeholders.put("countdown", "" + (clone.getTime() - time.intValue()));
						HashMap<String, String> phs = new HashMap<String, String>();
						phs.putAll(placeholders);
						for (String uuid : clone.dispatchRecipients()) {
							AdvancedCoreUser user = plugin.getUserManager().getUser(UUID.fromString(uuid));
							user.sendMessage(msg, phs);

							if (plugin.getRewardHandler().hasRewards(ConfigPerks.getInstance().getData(perk.getPerk()),
									ConfigPerks.getInstance().getCountDownEffectPath())) {
								new RewardBuilder(ConfigPerks.getInstance().getData(perk.getPerk()),
										ConfigPerks.getInstance().getCountDownEffectPath()).setGiveOffline(false)
										.setGiveOffline(false).send(user);
							} else {
								new RewardBuilder(plugin.getConfigFile().getData(),
										plugin.getConfigFile().getCountDownEffectPath()).setGiveOffline(false)
										.setGiveOffline(false).send(user);
							}
						}
					}
				}, time * 1000L);
			}
		}

		// A command or reward may be irreversible even if a subsequent effect fails.
		// Validate before crossing that boundary, then retain expiry for partial grants.
		if (clone.getEffects().contains(null)) {
			throw new IllegalArgumentException("Unknown effect for " + clone.getPerk());
		}
		EffectHandler effects = java.util.Objects.requireNonNull(plugin.getEffectHandler());
		granted.run();
		RuntimeException partialFailure = null;
		try {
			effects.activate(clone, user);
		} catch (RuntimeException failure) {
			partialFailure = failure;
		}
		if (clone.isTimed()) {
			clone.setActive(true);
			if (!clone.isLastForever()) {
				Timestamp exp = new Timestamp(Calendar.getInstance().getTime().getTime() + 1000L * length);
				if (timestamp != null) {
					exp = timestamp;
				}

				clone.setExperation(user, exp.getTime(), timestamp != null);

				clone.scheduleDeactivation(user);
			} else {
				clone.setExperation(user, -1, timestamp != null);
				clone.setScheduledExpiry(-1);
			}
			activePerks.add(clone);
		}

		if (partialFailure != null) {
			throw partialFailure;
		}
		if (clone.getReActivateEffectsTimer() > 0) {
			final Perk clonedFinal = clone;
			timer.scheduleAtFixedRate(new TimerTask() {

				@Override
				public void run() {
					if (clonedFinal.isActive()) {
						plugin.getEffectHandler().activate(clonedFinal, user);
					} else {
						cancel();
					}

				}
			}, clone.getReActivateEffectsTimer() * 1000L, clone.getReActivateEffectsTimer() * 1000L);
		}

		if (perk.getEffects().contains(Effect.RandomToolRepair)) {
			final Perk clonedFinal = clone;
			double timing = clonedFinal.getIncreasePercent(Effect.RandomToolRepair);
			timer.scheduleAtFixedRate(new TimerTask() {

				@Override
				public void run() {
					RepairEffect repairEffect = new RepairEffect();
					if (clonedFinal.isActive() && clonedFinal.getEffects().contains(Effect.RandomToolRepair)) {
						for (String uuid : clonedFinal.getEffectedPlayers()) {
							repairEffect.repairRandomTool(Bukkit.getPlayer(UUID.fromString(uuid)));
						}
					} else {
						cancel();
					}

				}
			}, 1000, (long) timing);
		}

		if (perk.getEffects().contains(Effect.ToolRepair)) {
			final Perk clonedFinal = clone;
			double timing = clonedFinal.getIncreasePercent(Effect.ToolRepair);
			timer.scheduleAtFixedRate(new TimerTask() {

				@Override
				public void run() {
					RepairEffect repairEffect = new RepairEffect();
					if (clonedFinal.isActive() && clonedFinal.getEffects().contains(Effect.ToolRepair)) {
						for (String uuid : clonedFinal.getEffectedPlayers()) {
							repairEffect.repairTools(Bukkit.getPlayer(UUID.fromString(uuid)));
						}
					} else {
						cancel();
					}

				}
			}, 1000, (long) timing);
		}

		if (perk.getEffects().contains(Effect.RandomArmorRepair)) {
			final Perk clonedFinal = clone;
			double timing = clonedFinal.getIncreasePercent(Effect.RandomArmorRepair);
			timer.scheduleAtFixedRate(new TimerTask() {

				@Override
				public void run() {
					RepairEffect repairEffect = new RepairEffect();
					if (clonedFinal.isActive() && clonedFinal.getEffects().contains(Effect.RandomArmorRepair)) {
						for (String uuid : clonedFinal.getEffectedPlayers()) {
							repairEffect.repairRandomArmour(Bukkit.getPlayer(UUID.fromString(uuid)));
						}
					} else {
						cancel();
					}

				}
			}, 1000, (long) timing);
		}

		if (perk.getEffects().contains(Effect.ArmorRepair)) {
			final Perk clonedFinal = clone;
			double timing = clonedFinal.getIncreasePercent(Effect.ArmorRepair);
			timer.scheduleAtFixedRate(new TimerTask() {

				@Override
				public void run() {
					RepairEffect repairEffect = new RepairEffect();
					if (clonedFinal.isActive() && clonedFinal.getEffects().contains(Effect.ArmorRepair)) {
						for (String uuid : clonedFinal.getEffectedPlayers()) {
							repairEffect.repairArmour(Bukkit.getPlayer(UUID.fromString(uuid)));
						}
					} else {
						cancel();
					}

				}
			}, 1000, (long) timing);
		}

		if (perk.getEffects().contains(Effect.RandomAllRepair)) {
			final Perk clonedFinal = clone;
			double timing = clonedFinal.getIncreasePercent(Effect.RandomAllRepair);
			timer.scheduleAtFixedRate(new TimerTask() {

				@Override
				public void run() {
					RepairEffect repairEffect = new RepairEffect();
					if (clonedFinal.isActive() && clonedFinal.getEffects().contains(Effect.RandomAllRepair)) {
						for (String uuid : clonedFinal.getEffectedPlayers()) {
							repairEffect.repairRandomItem(Bukkit.getPlayer(UUID.fromString(uuid)));
						}
					} else {
						cancel();
					}

				}
			}, 1000, (long) timing);
		}

		if (perk.getEffects().contains(Effect.AllRepair)) {
			final Perk clonedFinal = clone;
			double timing = clonedFinal.getIncreasePercent(Effect.AllRepair);
			timer.scheduleAtFixedRate(new TimerTask() {

				@Override
				public void run() {
					RepairEffect repairEffect = new RepairEffect();
					if (clonedFinal.isActive() && clonedFinal.getEffects().contains(Effect.AllRepair)) {
						for (String uuid : clonedFinal.getEffectedPlayers()) {
							repairEffect.repairArmour(Bukkit.getPlayer(UUID.fromString(uuid)));
							repairEffect.repairTools(Bukkit.getPlayer(UUID.fromString(uuid)));
						}
					} else {
						cancel();
					}

				}
			}, 1000, (long) timing);
		}

		if (timestamp == null) {
			boolean perkRewards = plugin.getRewardHandler().hasRewards(ConfigPerks.getInstance().getData(perk.getPerk()),
					ConfigPerks.getInstance().getActivationEffectPath());
			for (String uuid : clone.getEffectedPlayers()) {
				if (perkRewards) {
					new RewardBuilder(ConfigPerks.getInstance().getData(perk.getPerk()),
							ConfigPerks.getInstance().getActivationEffectPath()).setGiveOffline(false)
							.send(plugin.getUserManager().getUser(UUID.fromString(uuid)));
				} else {
					new RewardBuilder(plugin.getConfigFile().getData(), plugin.getConfigFile().getActivationEffectPath())
							.setGiveOffline(false).send(plugin.getUserManager().getUser(UUID.fromString(uuid)));
				}
			}
		}

		if (plugin.getConfigFile().getBossBarEnabled() && clone.isTimed() && !clone.isLastForever()) {
			final BossBar bossBar = new BossBar(barTitle(clone, length),
					plugin.getConfigFile().getBossBarColor(), plugin.getConfigFile().getBossBarStyle(), 1);
			clone.setBossBar(bossBar);

			for (String uuid : clone.getEffectedPlayers()) {
				Player player = Bukkit.getPlayer(UUID.fromString(uuid));
				if (player != null && plugin.getMcperksUserManager().getMCPerksUser(player).isUseBossBar()) {
					bossBar.addPlayer(player,
							plugin.getConfigFile().getBossBarHideInDelay());
				}
			}

			scheduleBarUpdate(clone, bossBar, Math.max(1, length));
		}

		if (timestamp != null) return;
		clone.announcePerk(user.getPlayerName(), length);

		plugin.getMcperksServerData()
				.addPerkHistory(user.getPlayerName() + ":" + ArrayUtils.makeStringList(clone.getEffectedPlayers()) + ":"
						+ perk.getName() + ":" + perk.getPerkType().toString() + ":" + System.currentTimeMillis());

		printActivePerks();

		if (plugin.getConfigFile().getLogActivation() && activationLog != null)

		{

			String str = new SimpleDateFormat("EEE, d MMM yyyy HH:mm").format(Calendar.getInstance().getTime());
			activationLog
					.logToFile(str + " Activated perk " + perk.getName() + " by " + clone.getActivater().getPlayerName()
							+ ". Affected users: " + ArrayUtils.makeStringList(clone.getEffectedPlayers())
							+ ". Lasted for " + length + " Perk type: " + clone.getPerkType().toString());
		}
	}

	public synchronized void addQue(MCPerksUser user, Perk perk) {
		enqueue(user, perk);
	}

	public synchronized boolean enqueue(MCPerksUser user, Perk perk) {
		// Keep the first pending request for a player, even across wrapper instances.
		for (MCPerksUser waiting : que.keySet()) {
			if (waiting.getUUID().equals(user.getUUID())) {
				return false;
			}
		}
		que.put(user, perk);
		return true;
	}

	public synchronized void checkQue() {
		while (!que.isEmpty() && activePerks.isEmpty() && !plugin.hasPendingRestores()) {
			Iterator<Entry<MCPerksUser, Perk>> iterator = que.entrySet().iterator();
			Entry<MCPerksUser, Perk> entry = iterator.next();
			MCPerksUser user = entry.getKey();
			Perk current = loadedPerks.get(entry.getValue().getPerk());
			iterator.remove();
			if (current != null) {
				try {
					current.runPerk(user);
				} catch (RuntimeException failure) {
					plugin.getLogger().log(java.util.logging.Level.SEVERE,
							"Failed queued perk " + current.getPerk(), failure);
				}
			}
		}
	}

	public synchronized void clearQueue() {
		que.clear();
	}

	public void copyPerks() throws IOException {
		File file = new File(plugin.getDataFolder(), "Perks");
		if (!file.exists()) {
			CodeSource src = this.getClass().getProtectionDomain().getCodeSource();
			if (src != null) {
				URL jar = src.getLocation();
				ZipInputStream zip = null;
				zip = new ZipInputStream(jar.openStream());
				while (true) {
					ZipEntry e;
					e = zip.getNextEntry();
					if (e == null) {
						break;
					}
					String name = e.getName();
					if (name.startsWith("Perks")) {
						// plugin.debug(name);
						String[] list = name.split("/");
						if (list.length > 1) {
							if (!list[1].equals("")) {
								if (!new File(plugin.getDataFolder(), "Perks" + File.separator + list[1]).exists()) {
									plugin.saveResource(name, false);
								}
							}
						}
					}
				}
			} else {
				plugin.debug("Failed to copy perks");
			}
		} else {
			plugin.debug("Perk folder already exists, not generating perks");
		}
	}

	public boolean effectActive(Effect effect, String uuid, String world) {
		ListIterator<Perk> it = activePerks.listIterator();
		while (it.hasNext()) {
			Perk perk = it.next();
			if (perk.getEffects().contains(effect)) {
				if (uuid == null || perk.getEffectedPlayers().contains(uuid)) {
					// plugin.debug("Effect active, " + effect.toString() + " for " + uuid);
					if (perk.isNotInDisabledWorld(world)) {
						return true;
					}
				}
			}
		}
		return false;
	}

	public double effectActiveModifier(Effect effect, String uuid, int defaultValue, String world) {
		ListIterator<Perk> it = activePerks.listIterator();
		while (it.hasNext()) {
			Perk perk = it.next();
			if (perk.getEffects().contains(effect)) {
				if (uuid == null || perk.getEffectedPlayers().contains(uuid)) {
					// plugin.debug("Effect active, " + effect.toString() + " for " + uuid);

					for (Effect e : perk.getEffects()) {
						if (e.equals(effect)) {
							if (perk.isNotInDisabledWorld(world)) {
								return perk.getIncreasePercent(e);
							}
						}
					}
				}
			}
		}
		return defaultValue;
	}

	/**
	 * Gets the loaded perks.
	 *
	 * @return the loaded perks
	 */
	public Map<String, Perk> getLoadedPerks() {
		return loadedPerks;
	}

	/**
	 * Gets the perk.
	 *
	 * @param key the key
	 * @return the perk
	 */
	public Perk getPerk(String key) {
		try {
			return loadedPerks.get(key);
		} catch (ClassCastException | NullPointerException ex) {
			return null;
		}
	}

	public Perk getActivePerk(MCPerksUser user, Perk p) {
		for (Perk perk : MCPerksMain.plugin.getPerkHandler().getActivePerks()) {
			if (perk.getPerk().equals(p.getPerk())) {
				if (perk.getActivater().getPlayerName().equals(user.getPlayerName())) {
					return perk;
				}
				if (perk.getPerkType().equals(PerkSystemType.ALL)) {
					return perk;
				}
			}

		}
		return p;
	}

	public void loadActivePerks() {
		// Snapshot before startup consumes OfflinePerk. The legacy scan must never
		// rediscover a restored permanent grant as a fresh activation.
		ConfigurationSection saved = plugin.getMcperksServerData().getData().getConfigurationSection("OfflinePerk");
		java.util.Set<String> savedGrants = new java.util.HashSet<String>();
		java.util.Set<String> savedGlobal = new java.util.HashSet<String>();
		if (saved != null) {
			for (String id : saved.getKeys(false)) {
				ConfigurationSection records = saved.getConfigurationSection(id);
				if (records == null) continue;
				for (String name : records.getKeys(false)) {
					savedGrants.add(id + "." + name);
					savedGlobal.add(name);
				}
			}
		}
		List<Perk> definitions = new ArrayList<>(getLoadedPerks().values());
		java.util.Set<String> permanentGlobal = new java.util.HashSet<String>();
		for (Perk definition : definitions) {
			if (definition.getPerkType() == PerkSystemType.ALL
					&& plugin.getMcperksServerData().getPerkExperation(definition) == -1) {
				permanentGlobal.add(definition.getPerk());
			}
		}
		plugin.getBukkitScheduler().runTaskAsynchronously(plugin, () -> {
			java.util.Set<String> global = new java.util.HashSet<>(savedGlobal);
			for (String uuid : plugin.getUserManager().getAllUUIDs()) {
				if (!plugin.isEnabled()) return;
				MCPerksUser user = plugin.getMcperksUserManager().getMCPerksUser(UUID.fromString(uuid));
				user.userDataFetechMode(UserDataFetchMode.NO_CACHE);
				for (Perk perk : definitions) {
					String name = perk.getPerk();
					boolean all = perk.getPerkType() == PerkSystemType.ALL;
					if (all ? !global.add(name) : savedGrants.contains(uuid + "." + name)) continue;
					if (all ? !permanentGlobal.contains(name) : user.getPerkExperation(perk) != -1) continue;
					plugin.getBukkitScheduler().runTask(plugin, () -> {
						if (plugin.isEnabled() && getPerk(name) == perk && getActivePerk(user, perk) == perk) {
							activePerk(perk, user, -1, new Timestamp(-1));
						}
					});
				}
			}
		});
	}

	/**
	 * Load enabled perks.
	 * 
	 * @param loadperks loadperks
	 */
	public void loadEnabledPerks(boolean loadperks) {
		unloadedPerks.clear();
		// Swap in the finished list so a perk requested during a reload can still be found.
		Map<String, Perk> loaded = new HashMap<String, Perk>();
		for (String name : ConfigPerks.getInstance().getPerksNames(unloadedPerks::put)) {
			loadPerk(name, loaded);
		}
		loadedPerks = loaded;

		loadInvPerks();

		if (loadperks) {
			loadActivePerks();
		}

	}

	public void loadInvPerks() {
		// Build a fresh map so a removed or disabled perk cannot keep its old menu entry.
		Map<Integer, Perk> menu = new HashMap<Integer, Perk>();
		HashMap<Perk, Integer> perksSorted = new LinkedHashMap<Perk, Integer>();
		for (Perk perk : getLoadedPerks().values()) {
			perksSorted.put(perk, perk.getPriority());
		}

		boolean usePriority = false;
		for (Integer num : perksSorted.values()) {
			if (num.intValue() > 0) {
				usePriority = true;
			}
		}

		if (usePriority) {
			perksSorted = sortByValues(perksSorted, false);

			int count = 0;
			for (Perk perk : perksSorted.keySet()) {
				menu.put(count, perk);
				count++;
			}
		} else {
			Map<String, Perk> sortedMap = new TreeMap<String, Perk>();
			for (Perk perk : perksSorted.keySet()) {
				sortedMap.put(perk.getName(), perk);
			}

			int count = 0;
			for (Perk perk : sortedMap.values()) {
				menu.put(count, perk);
				count++;
			}
		}

		invPerks = menu;
	}

	public void loadPerk(String perkName) {
		loadPerk(perkName, loadedPerks);
	}

	private void loadPerk(String perkName, Map<String, Perk> loaded) {
		unloadedPerks.remove(perkName);
		try {
			Perk perk = new Perk(perkName);
			if (perk.isEnabled()) {
				plugin.debug("Loading perk: " + perk.getName() + " : " + perk.getPerkType().toString() + " effects: "
						+ perk.listEffects());
				loaded.put(perkName, perk);
			} else {
				unloadedPerks.put(perkName, "disabled configuration");
				plugin.debug("Perk " + perk.getName() + " not enabled");
			}
		} catch (Exception e) {
			unloadedPerks.put(perkName, "invalid configuration or load failure; see server log");
			plugin.getLogger().warning("Failed to load perk: " + perkName);
			e.printStackTrace();
		}

	}

	private void printActivePerks() {
		ArrayList<String> str = new ArrayList<String>();
		for (Perk active : activePerks) {
			str.add(active.getPerk() + ":" + ArrayUtils.makeStringList(active.getEffectedPlayers()));
		}
		plugin.debug("Active perks: " + ArrayUtils.makeStringList(str));
	}

	public void reload() {
		if (plugin.getConfigFile().getLoadDefaultPerks()) {
			try {
				copyPerks();
			} catch (IOException e) {
				plugin.getLogger().log(java.util.logging.Level.WARNING, "Failed to copy default perks", e);
			}
		}
		loadEnabledPerks(false);

	}

	public synchronized void remove(Perk pe, MCPerksUser user) {
		getActivePerks().remove(pe);
		checkQue();
		printActivePerks();
	}

	/**
	 * Sets the perk.
	 *
	 * @param key  the key
	 * @param perk the perk
	 */
	public void setPerk(String key, Perk perk) {
		loadedPerks.put(key, perk);
	}

	public HashMap<Perk, Integer> sortByValues(HashMap<Perk, Integer> unsortMap, final boolean order) {

		List<Entry<Perk, Integer>> list = new LinkedList<Entry<Perk, Integer>>(unsortMap.entrySet());

		// Sorting the list based on values
		Collections.sort(list, new Comparator<Entry<Perk, Integer>>() {
			@Override
			public int compare(Entry<Perk, Integer> o1, Entry<Perk, Integer> o2) {
				if (order) {
					return o1.getValue().compareTo(o2.getValue());
				} else {
					return o2.getValue().compareTo(o1.getValue());

				}
			}
		});

		// Maintaining insertion order with the help of LinkedList
		HashMap<Perk, Integer> sortedMap = new LinkedHashMap<Perk, Integer>();
		for (Entry<Perk, Integer> entry : list) {
			sortedMap.put(entry.getKey(), entry.getValue());
		}

		return sortedMap;
	}

	private static int resumeGrant(Perk grant, long deadline, long now) {
		int seconds = PerkDuration.remainingSeconds(deadline, now);
		if (seconds == 0) return 0;
		grant.setTime(seconds);
		// Never replay one-shot actions or change the shared definition on restart.
		ArrayList<Effect> ongoing = new ArrayList<>(grant.getEffects());
		// Shutdown ran DisableCommands for a paired capability. Restore its enable side.
		if (grant.getDisableCommands().isEmpty()) ongoing.removeIf(effect -> effect == Effect.Commands);
		ongoing.removeAll(java.util.List.of(Effect.GlobalCommands, Effect.Rewards,
				Effect.HealAll, Effect.CureHunger, Effect.CureSpells));
		grant.setRestorationEffects(ongoing);
		return seconds;
	}
}
