/*
 *
 */
package com.bencodez.mcperks.perk;

import java.util.ArrayList;
import java.util.Calendar;
import java.util.Collections;
import java.util.Date;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.Timer;
import java.util.TimerTask;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicBoolean;

import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.EntityType;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

import com.bencodez.advancedcore.api.item.ItemBuilder;
import com.bencodez.advancedcore.api.messages.PlaceholderUtils;
import com.bencodez.advancedcore.api.misc.MiscUtils;
import com.bencodez.advancedcore.api.misc.effects.BossBar;
import com.bencodez.advancedcore.api.rewards.RewardBuilder;
import com.bencodez.mcperks.MCPerksMain;
import com.bencodez.mcperks.configs.ConfigPerks;
import com.bencodez.mcperks.configs.PerkDuration;
import com.bencodez.mcperks.configs.Lang;
import com.bencodez.mcperks.data.ServerData;
import com.bencodez.mcperks.userapi.MCPerksUser;
import com.bencodez.simpleapi.array.ArrayUtils;
import com.bencodez.simpleapi.messages.MessageAPI;

import lombok.Getter;

// TODO: Auto-generated Javadoc
/**
 * The Class Perk.
 */
public class Perk {

	/** The perk. */
	private String perk;

	/** The name. */
	private String name;

	/** The description. */
	private String description;

	/** The time. */
	private int time;

	/** The cool down. */
	private int coolDown;

	@Getter
	private int serverWideCoolDown;

	/** The increase percent. */
	private double increasePercent;
	private final java.util.EnumMap<Effect, Double> modifiers = new java.util.EnumMap<>(Effect.class);
	private final java.util.Set<String> temporaryPermissions = new java.util.LinkedHashSet<>();
	private volatile boolean expired;
	boolean expired() {
		return expired;
	}

	java.util.Set<String> temporaryPermissions() {
		return java.util.Collections.unmodifiableSet(temporaryPermissions);
	}

	/** The limit. */
	private int limit;

	/** The special items. */
	// private ArrayList<String> specialItems;

	/** The is enabled. */
	private boolean isEnabled;

	private ArrayList<Effect> effects = new ArrayList<Effect>();

	private volatile boolean active;
	private final java.util.EnumMap<Effect, Long> repairIntervals = new java.util.EnumMap<>(Effect.class);

	private volatile long experation;

	@Getter
	private long scheduledExpiry;

	void setScheduledExpiry(long scheduledExpiry) {
		this.scheduledExpiry = scheduledExpiry;
	}

	private ArrayList<ItemStack> specialDrops;

	@Getter
	private ArrayList<Material> whitelistedTools;

	@Getter
	private HashMap<String, Integer> requiredEnchants;

	@Getter
	private ArrayList<Material> whitelistedBlocks;
	@Getter
	private ArrayList<Material> blacklistedBlocks;

	@Getter
	private ArrayList<EntityType> blackedListedMobs;

	private ArrayList<Material> blocks;

	private ArrayList<String> aliases;

	private ConfigurationSection item;

	private Set<String> potions;

	private HashMap<String, Integer> potionDurations;

	private HashMap<String, Integer> potionAmplifiers;

	private int priority;

	private ArrayList<String> flyWorlds;

	@Getter
	private PerkSystemType perkType;

	@Getter
	private final String audiencePermission;

	private ArrayList<String> commands;

	@Getter
	private ArrayList<String> globalCommands;

	@Getter
	private ArrayList<String> disableCommands;

	private ArrayList<String> mcmmoSkills;

	private BossBar bossBar;

	private ArrayList<String> effectedPlayers = new ArrayList<String>();

	private MCPerksUser activater;

	private ArrayList<String> disabledWorlds;

	@Getter
	private boolean invalidDisabledWorldsOverride;

	@Getter
	private int reActivateEffectsTimer;

	@Getter
	private MCPerksMain plugin = MCPerksMain.plugin;

	@Getter
	private boolean onlyGiveOnce;

	@Getter
	private boolean clearModifiers;

	@Getter
	private final VeinOptions veinOptions;

	public Perk(Perk perk) {
		veinOptions = perk.veinOptions;
		this.perk = perk.perk;
		name = perk.name;
		description = perk.description;
		time = perk.time;
		coolDown = perk.coolDown;
		increasePercent = perk.increasePercent;
		limit = perk.limit;
		isEnabled = perk.isEnabled;
		effects = new ArrayList<>(perk.effects);
		modifiers.putAll(perk.modifiers);
		temporaryPermissions.addAll(perk.temporaryPermissions);
		repairIntervals.putAll(perk.repairIntervals);
		active = perk.active;
		experation = perk.experation;
		specialDrops = perk.specialDrops;
		blocks = perk.blocks;
		aliases = perk.aliases;
		item = perk.item;
		potions = perk.potions;
		potionDurations = perk.potionDurations;
		potionAmplifiers = perk.potionAmplifiers;
		priority = perk.priority;
		flyWorlds = perk.flyWorlds;
		effectedPlayers = new ArrayList<String>();
		activater = perk.activater;
		commands = perk.commands;
		mcmmoSkills = perk.mcmmoSkills;
		perkType = perk.perkType;
		audiencePermission = perk.audiencePermission;
		serverWideCoolDown = perk.serverWideCoolDown;
		blackedListedMobs = perk.blackedListedMobs;
		whitelistedTools = perk.whitelistedTools;
		disabledWorlds = perk.disabledWorlds;
		invalidDisabledWorldsOverride = perk.invalidDisabledWorldsOverride;
		blacklistedBlocks = perk.blacklistedBlocks;
		whitelistedBlocks = perk.whitelistedBlocks;
		onlyGiveOnce = perk.onlyGiveOnce;
		disableCommands = perk.disableCommands;
		reActivateEffectsTimer = perk.reActivateEffectsTimer;
		clearModifiers = perk.clearModifiers;
		requiredEnchants = perk.requiredEnchants;
		globalCommands = perk.globalCommands;
	}

	/**
	 * Instantiates a new perk.
	 *
	 * @param perk the perk
	 */
	public Perk(String perk) {
		this.perk = perk;
		setPriority(ConfigPerks.getInstance().getPerkPriority(perk));
		name = ConfigPerks.getInstance().getPerkName(perk);
		description = ConfigPerks.getInstance().getPerkDescription(perk).replace("%TimeLasts%", "" + getTime());
		isEnabled = ConfigPerks.getInstance().getPerkEnabled(perk);
		time = ConfigPerks.getInstance().getPerkTimeLasts(perk);
		coolDown = ConfigPerks.getInstance().getPerkCoolDown(perk);
		serverWideCoolDown = ConfigPerks.getInstance().getPerkServerWideCoolDown(perk);
		limit = ConfigPerks.getInstance().getPerkLimit(perk);
		specialDrops = ConfigPerks.getInstance().getPerkSpecialDrops(perk);
		whitelistedTools = ConfigPerks.getInstance().getPerkWhiteListedTools(perk);
		blocks = ConfigPerks.getInstance().getPerkSpecialBlocks(perk);
		aliases = ConfigPerks.getInstance().getPerkAliases(perk);
		item = ConfigPerks.getInstance().getPerkItem(perk);
		potions = ConfigPerks.getInstance().getPerkPotions(perk);
		if (potions == null) {
			potions = new HashSet<String>();
		}
		potionDurations = new HashMap<String, Integer>();
		potionAmplifiers = new HashMap<String, Integer>();
		for (String potion : potions) {
			potionDurations.put(potion, ConfigPerks.getInstance().getPerkPotionDuraton(perk, potion));
			potionAmplifiers.put(potion, ConfigPerks.getInstance().getPerkPotionAmplifier(perk, potion));
		}

		flyWorlds = ConfigPerks.getInstance().getFlyWorlds(perk);
		experation = 0;
		commands = ConfigPerks.getInstance().getCommands(perk);
		mcmmoSkills = ConfigPerks.getInstance().getPerkMCMMOSkills(perk);
		perkType = ConfigPerks.getInstance().getPerkType(perk);
		audiencePermission = perkType == PerkSystemType.PERMISSION
				? ConfigPerks.getInstance().getAudiencePermission(perk) : "";
		if (perkType == PerkSystemType.PERMISSION && audiencePermission.isBlank()) {
			throw new IllegalArgumentException("Missing audience permission for " + perk);
		}

		increasePercent = ConfigPerks.getInstance().getPerkPercentIncrease(perk);

		blackedListedMobs = ConfigPerks.getInstance().getPerkBlackListedMobs(perk);

		for (String effectLine : ConfigPerks.getInstance().getPerkEffects(perk)) {
			String[] data = effectLine.split(":", 2);
			Effect effect = Effect.fromString(data[0]);
			if (effect == null) throw new IllegalArgumentException("Unknown effect for " + perk + ": " + data[0]);
			if (effect.isEffect(Effect.RandomToolRepair, Effect.ToolRepair,
					Effect.RandomArmorRepair, Effect.ArmorRepair, Effect.RandomAllRepair, Effect.AllRepair)) {
				repairIntervals.put(effect, data.length == 1 ? 1000L
						: PerkDuration.repairMillis(effectLine.substring(effectLine.indexOf(':') + 1)));
			} else if (effect == Effect.TempPermission) {
				if (data.length == 1) continue;
				for (String node : data[1].split("\\|")) {
					if (!node.isBlank()) temporaryPermissions.add(node.trim());
				}
			} else if (data.length == 2 && MessageAPI.isDouble(data[1])) {
				double value = Double.parseDouble(data[1]);
				if (Double.isFinite(value)) {
					modifiers.put(effect, value);
					// Legacy definitions use the first explicit percentage for later bare effects.
					if (increasePercent == -1 && effect.usesIncreasePercentage()) increasePercent = value;
				}
			} else if (effect.usesIncreasePercentage()) {
				modifiers.put(effect, increasePercent);
			}
			if (!effects.contains(effect)) effects.add(effect);
		}

		disabledWorlds = ConfigPerks.getInstance().getPerkDisabledWorlds(perk,
				invalid -> invalidDisabledWorldsOverride = invalid);
		whitelistedBlocks = ConfigPerks.getInstance().getPerkWhiteListedBlocks(perk);
		blacklistedBlocks = ConfigPerks.getInstance().getPerkBlackListedBlocks(perk);
		veinOptions = effects.contains(Effect.VeinMining)
				? VeinOptions.read(ConfigPerks.getInstance().getData(perk)) : null;
		onlyGiveOnce = ConfigPerks.getInstance().getOnlyGiveOnce(perk);
		disableCommands = ConfigPerks.getInstance().getDisableCommands(perk);

		reActivateEffectsTimer = ConfigPerks.getInstance().getPerkReActivateEffectsTimer(perk);
		clearModifiers = ConfigPerks.getInstance().getPerkClearModifiers(perk);
		requiredEnchants = new HashMap<String, Integer>();
		for (String enchant : ConfigPerks.getInstance().getPerkRequiredEnchants(perk)) {
			requiredEnchants.put(enchant, ConfigPerks.getInstance().getPerkRequiredEnchantsLevel(perk, enchant));
		}
		globalCommands = ConfigPerks.getInstance().getGlobalCommands(perk);
	}

	/**
	 * Activate perk.
	 * 
	 * @param user   user
	 * @param length length
	 */
	public void activatePerk(MCPerksUser user, int length) {
		if (rejectPendingRestore(user)) return;
		activater = user;
		plugin.getPerkHandler().activePerk(this, user, length, null);
	}

	public void addEffectedPlayer(String uuid) {
		if (!this.effectedPlayers.contains(uuid)) {
			// Offline data cannot be read on the server thread. Joining checks the ignore setting.
			if (Bukkit.getPlayer(UUID.fromString(uuid)) == null) {
				this.effectedPlayers.add(uuid);
				return;
			}
			MCPerksUser user = plugin.getMcperksUserManager().getMCPerksUser(UUID.fromString(uuid));
			if (!user.isIgnorePerkEffects()) {
				this.effectedPlayers.add(uuid);
			} else {
				user.sendMessage(Lang.getInstance().getIgnoreEffect());
			}
		}
	}

	/**
	 * Announce perk.
	 * 
	 * @param playerName playername
	 * @param length     length
	 */
	public void announcePerk(String playerName, int length) {
		if (playerName != null) {
			String msg = ConfigPerks.getInstance().getPerkActivated(perk).replace("%Player%", playerName)
					.replace("%Perk%", getName());
			ArrayList<Player> players = new ArrayList<Player>();
			for (String uuid : getEffectedPlayers()) {
				Player p = Bukkit.getPlayer(UUID.fromString(uuid));
				// Main.plugin.debug(uuid);
				if (p != null) {
					players.add(p);
				}
			}

			if (!msg.isEmpty()) {
				for (Player p : players) {
					p.sendMessage(MessageAPI.colorize(msg));
				}
			}

			if (isTimed() && !isLastForever()) {
				HashMap<String, String> placeholders = new HashMap<String, String>();
				placeholders.put("TimeLasts", "" + length);
				placeholders.put("TimeLastsMin", "" + length / 60);
				placeholders.put("TimeLastsHour", "" + length / 60 / 60);
				msg = PlaceholderUtils.replacePlaceHolder(ConfigPerks.getInstance().getPerkActivatedTimed(getPerk()),
						placeholders);
				if (!msg.isEmpty()) {
					for (Player p : players) {
						p.sendMessage(MessageAPI.colorize(msg));
					}
				}
			}
		}

	}

	public boolean checkServerWideCoolDown(MCPerksUser user) {
		Player player = user.getPlayer();
		if (player != null) {
			if (player.hasPermission("MCPerks.Perks.BypassCoolDown")) {
				return true;
			}
		}
		long time = MCPerksMain.plugin.getMcperksServerData().getData().getLong(getPerk() + ".CoolDown", 0);
		if (time > 0) {
			Date date = new Date(time);
			Date now = new Date();
			if (now.before(date)) {
				// in cooldown
				return false;
			}
		}
		return true;
	}

	public boolean checkCoolDown(MCPerksUser user) {
		Player player = user.getPlayer();
		if (player != null) {
			if (player.hasPermission("MCPerks.Perks.BypassCoolDown")) {
				return true;
			}
		}
		long time = user.getPerkCoolDown(this);
		Date date = new Date(time);
		Date now = new Date();
		if (now.before(date)) {
			// in cooldown
			return false;
		}
		return true;
	}

	public boolean checkTimesUsed(MCPerksUser user) {
		if (getLimit() == 0) {
			return true;
		}
		int used = user.getPerkTimesUsed(this);
		if (used >= getLimit()) {

			return false;
		}
		return true;
	}

	@Override
	public Perk clone() {
		return new Perk(this);
	}

	public synchronized void suspendForRestart() {
		if (!isActive()) return;
		finish(activater, true);
	}

	public synchronized void deactivatePerk(MCPerksUser user) {
		finish(user, false);
	}

	private void finish(MCPerksUser user, boolean restarting) {
		if (restarting && getPerkType() != PerkSystemType.ALL) {
			// User storage is already closed. OfflinePerk holds the deadline to restore.
			experation = 0;
		} else {
			setExperation(user, 0);
		}
		expired = true;
		setActive(false);
		// Main.plugin.getEffectHandler().deactivate(this);
		MCPerksMain.plugin
				.debug("Perk '" + getPerk() + "' deactivated for " + ArrayUtils.makeStringList(getEffectedPlayers()));
		ArrayList<String> cleanup = new ArrayList<>(restartRecipients());
		for (Effect effect : getEffects()) {
			// World changes can enable flight even for passive-only recipients.
			effect.removeEffect(plugin, this, effect == Effect.Fly ? allRecipients() : cleanup);
		}

		if (!restarting) notifyDeactivation(user);
		else if (getBossBar() != null) getBossBar().hide();
	}

	private void notifyDeactivation(MCPerksUser user) {
		String msg = ConfigPerks.getInstance().getPerkDeactivated(perk).replace("%Perk%", getName());
		// ArrayList<User> users = new ArrayList<User>();
		boolean perkRewards = plugin.getRewardHandler().hasRewards(ConfigPerks.getInstance().getData(perk),
				ConfigPerks.getInstance().getDeactivationEffect());
		for (String uuid : dispatchRecipients()) {
			MCPerksUser u = plugin.getMcperksUserManager().getMCPerksUser(UUID.fromString(uuid));
			if (!msg.isEmpty()) {
				u.sendMessage(msg);
			}
			// users.add(u);
			if (perkRewards) {
				new RewardBuilder(ConfigPerks.getInstance().getData(perk),
						ConfigPerks.getInstance().getDeactivationEffect()).setGiveOffline(false).send(user);
			} else {
				new RewardBuilder(plugin.getConfigFile().getData(), plugin.getConfigFile().getDeactivationEffect())
						.setGiveOffline(false).send(user);
			}
		}

		if (getBossBar() != null) {
			Bukkit.getScheduler().runTask(MCPerksMain.plugin, new Runnable() {

				@Override
				public void run() {
					try {
						getBossBar().hide();
						setBossBar(null);
					} catch (Exception e) {
						e.printStackTrace();
					}
				}
			});

		}
		Perk p = this;

		MCPerksMain.plugin.getPerkHandler().remove(p, user);

	}

	public void execute(MCPerksUser user, int length) {
		if (rejectPendingRestore(user)) return;
		startCooldowns(user);
		activatePerk(user, length);
	}

	private void startCooldowns(MCPerksUser user) {
		user.setPerkCoolDown(this, MiscUtils.getInstance().addSeconds(new Date(), getCoolDown()).getTime());
		if (getServerWideCoolDown() > 0) {
			setServerCoolDownTime(MiscUtils.getInstance().addSeconds(new Date(), getServerWideCoolDown()).getTime());
		}
	}

	public void setServerCoolDownTime(long time) {
		ServerData server = plugin.getMcperksServerData();
		server.getData().set(getPerk() + ".CoolDown", time);
		server.saveData();
	}

	public void forcePerk(String name) {
		forcePerk(name, getTime());
	}

	public void forcePerk(String name, int length) {
		MCPerksUser user = plugin.getMcperksUserManager().getMCPerksUser(name);
		if (isActive()) {
			user.sendMessage(ConfigPerks.getInstance().getPerkAlreayActive(perk));
			return;
		}

		execute(plugin.getMcperksUserManager().getMCPerksUser(name), length);
	}

	/**
	 * @return the activater
	 */
	public MCPerksUser getActivater() {
		return activater;
	}

	public ArrayList<String> getAliases() {
		return aliases;
	}

	public ArrayList<Material> getBlocks() {
		return blocks;
	}

	public BossBar getBossBar() {
		return bossBar;
	}

	// Keep recipients for expiry cleanup even if they lose eligibility on reconnect.
	private final java.util.Set<String> suspended = java.util.concurrent.ConcurrentHashMap.newKeySet();

	public void setModifiersSuspended(String id, boolean suspend) {
		if (suspend) {
			if (effectedPlayers.contains(id)) {
				suspended.add(id);
				effectedPlayers.remove(id);
			}
		} else if (suspended.remove(id) && !effectedPlayers.contains(id)) {
			effectedPlayers.add(id);
		}
	}

	// OnlyGiveOnce limits dispatch, not membership in the passive listener audience.
	private Set<String> originalRecipients;

	public boolean receivedActivation(String id) {
		return originalRecipients == null || originalRecipients.contains(id);
	}

	ArrayList<String> dispatchRecipients() {
		if (originalRecipients == null) return effectedPlayers;
		ArrayList<String> recipients = new ArrayList<>(effectedPlayers);
		recipients.retainAll(originalRecipients);
		return recipients;
	}

	public List<String> restartRecipients() {
		return originalRecipients == null ? allRecipients() : new ArrayList<>(originalRecipients);
	}

	private ArrayList<String> allRecipients() {
		Set<String> recipients = new HashSet<>(effectedPlayers);
		recipients.addAll(suspended);
		return new ArrayList<>(recipients);
	}

	void restoreRecipients(List<String> saved) {
		Set<String> previous = new HashSet<>();
		for (String id : saved) {
			try {
				previous.add(UUID.fromString(id).toString());
			} catch (IllegalArgumentException invalid) {
				// Ignore malformed entries without expanding the original audience.
			}
		}
		if (perkType != PerkSystemType.ALL && perkType != PerkSystemType.PERMISSION) {
			previous.retainAll(effectedPlayers);
			effectedPlayers.retainAll(previous);
		}
		originalRecipients = new HashSet<>(previous);
		previous.removeAll(effectedPlayers);
		// Towny and Factions supply their full membership during activation. Never
		// restore former members merely because their UUID was saved before restart.
		if (perkType == PerkSystemType.ALL || perkType == PerkSystemType.PERMISSION) {
			suspended.addAll(previous);
		}
	}

	public boolean modifiersSuspended(String id) {
		return suspended.contains(id);
	}

	private final Set<String> pendingCommands = java.util.concurrent.ConcurrentHashMap.newKeySet();

	void deferOfflineCommands() {
		if (!effects.contains(Effect.Commands) || disableCommands.isEmpty()) return;
		for (String id : restartRecipients()) {
			if (suspended.contains(id) || Bukkit.getPlayer(UUID.fromString(id)) == null) pendingCommands.add(id);
		}
	}

	public void resumePairedCommands(Player player, boolean audienceAllowed) {
		String id = player.getUniqueId().toString();
		if (!pendingCommands.contains(id) || !isActive()) return;
		if (perkType == PerkSystemType.PERMISSION && !audienceAllowed) return;
		if (!effectedPlayers.contains(id) || plugin.getMcperksUserManager().getMCPerksUser(player).isIgnorePerkEffects()) return;
		if (pendingCommands.remove(id)) {
			Effect.Commands.runEffect(plugin, this, null, new ArrayList<>(List.of(id)));
		}
	}

	public ArrayList<String> getCommands() {
		return commands;
	}

	/**
	 * Gets the cool down.
	 *
	 * @return the cool down
	 */
	public int getCoolDown() {
		return coolDown;
	}

	/**
	 * Gets the description.
	 *
	 * @return the description
	 */
	public String getDescription() {
		return description;
	}

	/**
	 * @return the effectedPlayers
	 */
	public ArrayList<String> getEffectedPlayers() {
		return effectedPlayers;
	}

	// Restoration skips one-shot actions once. Timers and later joins use the full definition.
	private List<Effect> restorationEffects;

	void setRestorationEffects(List<Effect> effects) {
		restorationEffects = effects;
	}

	List<Effect> nextActivationEffects() {
		if (restorationEffects == null) return getEffects();
		List<Effect> initial = restorationEffects;
		restorationEffects = null;
		return initial;
	}

	public ArrayList<Effect> getEffects() {
		return effects;
	}

	/** Tests the active grant without reloading its persisted expiry on a gameplay tick. */
	public boolean hasUnexpiredActivation(long nowMillis) {
		long endMillis = experation;
		return endMillis < 0 || endMillis > nowMillis;
	}

	/** Reads the saved expiry. Another grant of this perk may have written it, so the active deadline is unchanged. */
	public long getExperation(MCPerksUser user) {
		if (getPerkType().equals(PerkSystemType.ALL)) {
			return MCPerksMain.plugin.getMcperksServerData().getPerkExperation(this);
		}
		return user.getPerkExperation(this);
	}

	/**
	 * @return the flyWorlds
	 */
	public ArrayList<String> getFlyWorlds() {
		return flyWorlds;
	}

	/**
	 * Gets the increase percent.
	 * 
	 * @param effect effect
	 *
	 * @return the increase percent
	 */
	public double getIncreasePercent(Effect effect) {
		Long interval = repairIntervals.get(effect);
		if (interval != null) return interval;
		for (Effect eff : effects) {
			if (eff.isEffect(effect)) {
				return modifiers.getOrDefault(effect, 1.0);
			}
		}
		return increasePercent;
	}

	public ItemBuilder getItem(MCPerksUser user) {
		return new ItemBuilder(item).setName(getItemName()).setLore(getItemLore(user));
	}

	public String[] getItemLore(MCPerksUser user) {
		ArrayList<String> lore = new ArrayList<String>();
		if (isPerkActive(user)) {
			lore.addAll(ConfigPerks.getInstance().getLoreActive(getPerk()));
		} else if (!checkTimesUsed(user)) {
			lore.addAll(ConfigPerks.getInstance().getLoreLimitReached(getPerk()));
		} else if (!checkCoolDown(user) || !checkServerWideCoolDown(user)) {
			lore.addAll(ConfigPerks.getInstance().getLoreInCoolDown(getPerk()));
		} else {
			lore.addAll(ConfigPerks.getInstance().getLoreAvailable(getPerk()));
		}

		boolean hasPerm = false;
		if (user != null) {
			Player player = user.getPlayer();
			if (player != null) {
				hasPerm = player.hasPermission("mcperks." + getPerk());
			}
		} else {
			return new String[0];
		}

		long left = getExperation(user) - Calendar.getInstance().getTime().getTime();
		long coolDownTime = user.getPerkCoolDown(this);
		if (coolDownTime < MCPerksMain.plugin.getMcperksServerData().getData().getLong(getPerk() + ".CoolDown", 0)) {
			coolDownTime = MCPerksMain.plugin.getMcperksServerData().getData().getLong(getPerk() + ".CoolDown");
		}
		long cooldown = coolDownTime - Calendar.getInstance().getTime().getTime();

		HashMap<String, String> placeholders = new HashMap<String, String>();
		int timeLasts = getTime();
		placeholders.put("TimeLasts", "" + timeLasts);
		placeholders.put("Activations", "" + user.getActivations());
		placeholders.put("PerkActivations", "" + user.getActivations(perk));
		placeholders.put("TimeLastsMin", "" + (timeLasts / 60));
		placeholders.put("TimeLastsHour", "" + (timeLasts / 60 / 60));
		placeholders.put("Description", getDescription());
		placeholders.put("HasPerm", Boolean.toString(hasPerm));
		placeholders.put("CoolDownLeft", PerkDuration.display(cooldown));
		placeholders.put("TimeLeft", isLastForever() ? "Forever" : PerkDuration.display(left));
		placeholders.put("CoolDown", PerkDuration.display(getCoolDown() * 1000L));

		lore = PlaceholderUtils.replacePlaceHolder(lore, placeholders);
		return ArrayUtils.convert(lore);
	}

	public String getItemName() {
		return "&c" + getName();
	}

	/**
	 * Gets the limit.
	 *
	 * @return the limit
	 */
	public int getLimit() {
		return limit;
	}

	public ArrayList<String> getMcmmoSkills() {
		return mcmmoSkills;
	}

	/**
	 * Gets the name.
	 *
	 * @return the name
	 */
	public String getName() {
		return name;
	}

	/**
	 * Gets the perk.
	 *
	 * @return the perk
	 */
	public String getPerk() {
		return perk;
	}

	public String getPermission() {
		return "MCPerks." + getPerk();
	}

	public HashMap<String, Integer> getPotionAmplifiers() {
		return potionAmplifiers;
	}

	public HashMap<String, Integer> getPotionDurations() {
		return potionDurations;
	}

	public Set<String> getPotions() {
		return potions;
	}

	public int getPriority() {
		return priority;
	}

	public ArrayList<ItemStack> getSpecialDrops() {
		return specialDrops;
	}

	/**
	 * Gets the time.
	 *
	 * @return the time
	 */
	public int getTime() {
		if (time == 0) {
			time = ConfigPerks.getInstance().getPerkTimeLasts(getPerk());
		}
		return time;
	}

	public void giveEffect(Player player) {
		for (Effect effect : getEffects()) {
			ArrayList<String> uuids = new ArrayList<String>();
			uuids.add(player.getUniqueId().toString());
			effect.runEffect(plugin, this, null, uuids);
		}
	}

	public boolean hasEffect(Effect effect) {
		return getEffects().contains(effect);
	}

	/** Checks the activation already held in memory without rereading user storage. */
	public boolean isActiveAt(long timeMillis) {
		return isActive() && (isLastForever() || experation > timeMillis);
	}

	public boolean isActive() {
		return active;
	}

	/**
	 * Checks if is enabled.
	 *
	 * @return true, if is enabled
	 */
	public boolean isEnabled() {
		return isEnabled;
	}

	/** Existing grant deadline in memory; does not fetch or modify user storage. */
	public long getActiveDeadline() { return experation; }

	public boolean isLastForever() {
		if (getTime() < 0) {
			return true;
		}
		return false;
	}

	public boolean isPerkActive(MCPerksUser user) {
		for (Perk perk : MCPerksMain.plugin.getPerkHandler().getActivePerks()) {
			if (perk.getPerk().equals(getPerk())) {
				if (perk.getActivater().getPlayerName().equals(user.getPlayerName())) {
					return true;
				}
				if (perk.getPerkType().equals(PerkSystemType.ALL)) {
					return true;
				}
			}

		}
		return false;
	}

	public boolean isTimed() {
		if (getTime() == 0) {
			return false;
		}
		return true;
	}

	public List<String> getDisabledWorlds() {
		return Collections.unmodifiableList(disabledWorlds);
	}

	public boolean isNotInDisabledWorld(String world) {
		if (world != null && !world.isEmpty()) {
			for (String str : disabledWorlds) {
				if (str.equalsIgnoreCase(world)) {
					return false;
				}
			}
		}
		return true;
	}

	// The persisted record owns this slot until the async callback has installed the grant.
	// Keep it separate from isPerkActive: disable-on-click needs an actual active instance.
	boolean rejectPendingRestore(MCPerksUser user) {
		ConfigurationSection pending = plugin.getMcperksServerData().getData().getConfigurationSection("OfflinePerk");
		if (pending == null) return false;
		long now = System.currentTimeMillis();
		String suffix = "." + getPerk() + ".Experiaton";
		if (getPerkType() == PerkSystemType.ALL) {
			for (String id : pending.getKeys(false)) {
				if (PerkDuration.remainingSeconds(pending.getLong(id + suffix), now) != 0) {
					try {
						UUID.fromString(id);
					} catch (IllegalArgumentException malformed) {
						continue;
					}
					return reportPendingRestore(user, id);
				}
			}
		} else if (user != null && PerkDuration.remainingSeconds(pending.getLong(user.getUUID() + suffix), now) != 0) {
			return reportPendingRestore(user, user.getUUID());
		}
		return false;
	}

	private boolean reportPendingRestore(MCPerksUser user, String owner) {
		plugin.retryOfflinePerk(owner, getPerk());
		if (user != null) user.sendMessage(ConfigPerks.getInstance().getPerkAlreayActive(getPerk()));
		return true;
	}

	public void runPerk(MCPerksUser user) {
		PerkHandler handler = plugin.getPerkHandler();
		synchronized (handler) {
			if (rejectPendingRestore(user) || !handler.activating.add(getPerk())) {
				return;
			}
			try {
				tryActivate(user);
			} finally {
				handler.activating.remove(getPerk());
			}
		}
	}

	private void tryActivate(MCPerksUser user) {

		if (user.isInWorld(disabledWorlds)) {
			user.sendMessage(Lang.getInstance().getDisabledWorlds());
			return;
		}

		if (isPerkActive(user) && !plugin.getConfigFile().getAllowDuplicatePerksActive()) {
			user.sendMessage(ConfigPerks.getInstance().getPerkAlreayActive(perk));
			return;
		}

		if (!checkTimesUsed(user)) {
			user.sendMessage(ConfigPerks.getInstance().getPerkLimitReached(perk));
			return;
		}

		long coolDownTime = user.getPerkCoolDown(plugin.getPerkHandler().getPerk(perk));
		if (coolDownTime < plugin.getMcperksServerData().getData().getLong(perk + ".CoolDown", 0)) {
			coolDownTime = plugin.getMcperksServerData().getData().getLong(perk + ".CoolDown");
		}
		long cooldown = coolDownTime - Calendar.getInstance().getTime().getTime();
		String coolDown = PerkDuration.display(cooldown);

		if (!checkCoolDown(user)) {
			user.sendMessage(ConfigPerks.getInstance().getPerkInCoolDown(perk), "cooldown", coolDown);
			return;
		}

		if (!checkServerWideCoolDown(user)) {
			user.sendMessage(ConfigPerks.getInstance().getPerkInCoolDown(perk), "cooldown", coolDown);
			return;
		}

		if (plugin.getConfigFile().getLimitPermission()) {
			if (user.getPerkLimit() != -1) {
				if (user.getActivePerks() + 1 > user.getPerkLimit()) {
					user.sendMessage(ConfigPerks.getInstance().getPerkLimitReached(perk));
					return;
				}
			}
		}

		runPerkPerk(user, false);
	}

	public void runPerkPerk(MCPerksUser user, boolean globalActivation) {
		if (rejectPendingRestore(user)) return;
		boolean limited = plugin.getConfigFile().getLimitActivations();
		boolean usePerkCredit = limited && user.getActivations(getPerk()) > 0;
		if (limited && !usePerkCredit && user.getActivations() <= 0) {
			user.sendMessage(ConfigPerks.getInstance().getPerkLimitReached(perk));
			return;
		}
		// Queued requests are revalidated when dequeued. No credit is reserved here.
		if (plugin.getConfigFile().getPerkQue()
				&& (!plugin.getPerkHandler().getActivePerks().isEmpty() || plugin.hasPendingRestores())) {
			if (!plugin.getPerkHandler().enqueue(user, this)) {
				user.sendMessage(Lang.getInstance().getData().getString("AlreadyQueued", "&cYou already have a perk queued."));
				return;
			}
			user.sendMessage(ConfigPerks.getInstance().getPerkAddedToQue(perk));
			return;
		}

		if (usePerkCredit) {
			user.addActivation(getPerk(), -1);
		} else if (limited) {
			user.addActivation(-1);
		}
		// Only failures before effect dispatch are safe to refund.
		AtomicBoolean granted = new AtomicBoolean();
		try {
			activater = user;
			plugin.getPerkHandler().activePerk(this, user, getTime(), null, () -> granted.set(true));
		} finally {
			if (granted.get()) {
				if (getLimit() > 0) {
					user.setPerkTimesUsed(this, user.getPerkTimesUsed(this) + 1);
				}
				startCooldowns(user);
			}
			if (!granted.get() && limited) {
				if (usePerkCredit) {
					user.addActivation(getPerk(), 1);
				} else {
					user.addActivation(1);
				}
			}
		}
	}

	public void scheduleDeactivation(final MCPerksUser user) {
		long deadline = experation;
		if (deadline > 0 && !isLastForever()) {
			TimerTask deactivate = new TimerTask() {

				@Override
				public void run() {
					synchronized (Perk.this) {
						if (isActive()) deactivatePerk(user);
					}
				}
			};
			new Timer().schedule(deactivate, new Date(deadline));
			scheduledExpiry = deadline;
		}
	}

	/**
	 * @param activater the activater to set
	 */
	public void setActivater(MCPerksUser activater) {
		this.activater = activater;
	}

	public void setActive(boolean active) {
		this.active = active;
	}

	public void setAliases(ArrayList<String> aliases) {
		this.aliases = aliases;
	}

	public void setBlocks(ArrayList<Material> blocks) {
		this.blocks = blocks;
	}

	public void setBossBar(BossBar bossBar) {
		this.bossBar = bossBar;
	}

	public void setCommands(ArrayList<String> commands) {
		this.commands = commands;
	}

	/**
	 * Sets the cool down.
	 *
	 * @param coolDown the new cool down
	 */
	public void setCoolDown(int coolDown) {
		this.coolDown = coolDown;
	}

	/**
	 * Sets the description.
	 *
	 * @param description the new description
	 */
	public void setDescription(String description) {
		this.description = description;
	}

	public void setEffects(ArrayList<Effect> effects) {
		this.effects = effects;
	}

	/**
	 * Sets the enabled.
	 *
	 * @param isEnabled the new enabled
	 */
	public void setEnabled(boolean isEnabled) {
		this.isEnabled = isEnabled;
	}

	public void setExperation(MCPerksUser user, long experation) {
		setExperation(user, experation, false);
	}

	void setExperation(MCPerksUser user, long experation, boolean restoring) {
		if (getPerkType().equals(PerkSystemType.ALL)) {
			MCPerksMain.plugin.getMcperksServerData().setPerkExperation(this, experation, restoring);
		} else {
			user.setPerkExperation(this, experation);
		}
		this.experation = experation;
	}

	/**
	 * @param flyWorlds the flyWorlds to set
	 */
	public void setFlyWorlds(ArrayList<String> flyWorlds) {
		this.flyWorlds = flyWorlds;
	}

	/**
	 * Sets the increase percent.
	 *
	 * @param increasePercent the new increase percent
	 */
	public void setIncreasePercent(int increasePercent) {
		this.increasePercent = increasePercent;
	}

	/**
	 * @param item the item to set
	 */
	public void setItem(ConfigurationSection item) {
		this.item = item;
	}

	/**
	 * Sets the limit.
	 *
	 * @param limit the new limit
	 */
	public void setLimit(int limit) {
		this.limit = limit;
	}

	/**
	 * Sets the name.
	 *
	 * @param name the new name
	 */
	public void setName(String name) {
		this.name = name;
	}

	/**
	 * Sets the perk.
	 *
	 * @param perk the new perk
	 */
	public void setPerk(String perk) {
		this.perk = perk;
	}

	public void setPotionAmplifiers(HashMap<String, Integer> potionAmplifiers) {
		this.potionAmplifiers = potionAmplifiers;
	}

	public void setPotionDurations(HashMap<String, Integer> potionDurations) {
		this.potionDurations = potionDurations;
	}

	public void setPotions(Set<String> potions) {
		this.potions = potions;
	}

	public void setPriority(int priority) {
		this.priority = priority;
	}

	public void setSpecialDrops(ArrayList<ItemStack> specialDrops) {
		this.specialDrops = specialDrops;
	}

	/**
	 * Sets the time.
	 *
	 * @param time the new time
	 */
	public void setTime(int time) {
		this.time = time;
	}

	public void startUp(MCPerksUser user) {
		experation = getExperation(user);
		if (experation != 0) {
			if (experation != -1) {
				setActive(true);
				scheduleDeactivation(user);
			} else {
				activatePerk(null, getTime());
			}
		}
	}

	public String listEffects() {
		String str = "";
		for (Effect effect : getEffects()) {
			str += effect.toString() + ":" + getIncreasePercent(effect) + " ";
		}
		return str;
	}
}
