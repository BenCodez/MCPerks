package com.bencodez.mcperks.userapi;

import java.util.Collection;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

import org.bukkit.OfflinePlayer;
import org.bukkit.entity.Player;

import com.bencodez.advancedcore.api.player.UuidLookup;
import com.bencodez.advancedcore.api.user.usercache.UserDataManager;
import com.bencodez.advancedcore.api.user.usercache.keys.UserDataKeyInt;
import com.bencodez.advancedcore.api.user.usercache.keys.UserDataKeyString;
import com.bencodez.mcperks.MCPerksMain;
import com.bencodez.mcperks.configs.ConfigPerks;

public class UserManager {
	private MCPerksMain plugin;

	// Used only while a storage reload has emptied the user cache.
	private volatile Map<String, String> heldPreferences = new ConcurrentHashMap<>();

	public UserManager(MCPerksMain plugin) {
		this.plugin = plugin;
	}

	/** Remember display preferences so server-thread reads keep working while user storage reloads. */
	public void holdPreferences(Collection<? extends Player> players) {
		Map<String, String> held = new ConcurrentHashMap<>();
		for (Player player : players) {
			MCPerksUser user = getMCPerksUser(player);
			for (String key : new String[] { "IgnoreEffects", "UseBossBar" }) {
				try {
					String value = user.getPreference(key);
					held.put(player.getUniqueId() + key, value == null ? "" : value);
				} catch (IllegalStateException unavailable) {
					// This player's data has not loaded yet, so there is nothing to hold.
				}
			}
		}
		heldPreferences = held;
	}

	String heldPreference(String uuid, String key) {
		return heldPreferences.get(uuid + key);
	}

	void updateHeldPreference(String uuid, String key, String value) {
		heldPreferences.computeIfPresent(uuid + key, (ignored, old) -> value);
	}

	public MCPerksUser getMCPerksUser(OfflinePlayer player) {
		return getMCPerksUser(player.getUniqueId(), player.getName());
	}

	public MCPerksUser getMCPerksUser(Player player) {
		return getMCPerksUser(player.getUniqueId(), player.getName());
	}

	public MCPerksUser getMCPerksUser(String playerName) {
		return getMCPerksUser(UUID.fromString(UuidLookup.getInstance().getUUID(playerName)));
	}

	@SuppressWarnings("deprecation")
	public MCPerksUser getMCPerksUser(UUID uuid) {
		return new MCPerksUser(plugin, uuid);
	}

	@SuppressWarnings("deprecation")
	public MCPerksUser getMCPerksUser(UUID uuid, String playerName) {
		return new MCPerksUser(plugin, uuid, playerName);
	}

	public void addCachingKeys() {
		UserDataManager manager = plugin.getUserManager().getDataManager();
		manager.addKey(new UserDataKeyString("UseBossBar").setColumnType("VARCHAR(5)"));
		manager.addKey(new UserDataKeyString("IgnoreEffects").setColumnType("VARCHAR(5)"));
		manager.addKey(new UserDataKeyInt("Activations"));
		for (String perk : ConfigPerks.getInstance().getPerksNames()) {
			manager.addKey(new UserDataKeyInt("PerkActivations_" + perk));
			manager.addKey(new UserDataKeyInt(perk + "_TimesUsed"));
			manager.addKey(new UserDataKeyString("Experation_" + perk));
			manager.addKey(new UserDataKeyString(perk + "_CoolDown"));
		}

	}
}
