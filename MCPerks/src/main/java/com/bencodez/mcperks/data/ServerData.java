/*
 *
 */
package com.bencodez.mcperks.data;

import org.bukkit.configuration.file.FileConfiguration;

import com.bencodez.mcperks.MCPerksMain;
import com.bencodez.mcperks.perk.Perk;

// TODO: Auto-generated Javadoc
/**
 * The Class ServerData.
 */
public class ServerData {

	private MCPerksMain plugin;

	public ServerData(MCPerksMain plugin) {
		this.plugin = plugin;
	}

	public synchronized void addPerkHistory(String data) {
		if (!plugin.getConfigFile().getData().getBoolean("StorePerkHistory", false)) {
			return;
		}
		String path = "PerkHistory." + plugin.getTimeChecker().getTime().getMonth().toString();
		var entries = getData().getStringList(path);
		entries.add(data);
		getData().set(path, entries);
		saveData();
	}

	/**
	 * Gets the data.
	 *
	 * @return the data
	 */
	public FileConfiguration getData() {
		return plugin.getServerDataFile().getData();
	}

	public long getPerkExperation(Perk perk) {
		return getData().getLong("Experation." + perk.getPerk());
	}

	/**
	 * Reload data.
	 */
	public void reloadData() {
		plugin.getServerDataFile().reloadData();
	}

	/**
	 * Save data.
	 */
	public void saveData() {
		plugin.getServerDataFile().saveData();
	}

	public void setPerkExperation(Perk perk, long time) {
		getData().set("Experation." + perk.getPerk(), time);
		saveData();
	}

	public void saveOfflinePerk(Perk perk) {
		String path = "OfflinePerk." + perk.getActivater().getUUID() + "." + perk.getPerk() + ".Recipients";
		getData().set(path, perk.isOnlyGiveOnce() ? perk.restartRecipients() : null);
		if (perk.isLastForever()) {
			getData().set("OfflinePerk." + perk.getActivater().getUUID() + "." + perk.getPerk() + ".Experiaton", -1);
		} else {
			getData().set("OfflinePerk." + perk.getActivater().getUUID() + "." + perk.getPerk() + ".Experiaton",
					perk.getExperation(perk.getActivater()));
		}
	}

}
