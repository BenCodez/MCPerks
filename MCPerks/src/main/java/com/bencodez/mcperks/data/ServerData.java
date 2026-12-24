/*
 *
 */
package com.bencodez.mcperks.data;

import java.util.List;
import java.util.concurrent.TimeUnit;

import org.bukkit.configuration.file.FileConfiguration;

import com.bencodez.mcperks.MCPerksMain;
import com.bencodez.mcperks.perk.Perk;

// TODO: Auto-generated Javadoc
/**
 * The Class ServerData.
 */
public class ServerData {

	private MCPerksMain plugin;
	private boolean restoreSavePending;

	public ServerData(MCPerksMain plugin) {
		this.plugin = plugin;
	}

	public synchronized void addPerkHistory(String data) {
		if (!plugin.getConfigFile().getData().getBoolean("StorePerkHistory", false)) {
			return;
		}
		String path = "PerkHistory." + plugin.getTimeChecker().getTime().getMonth().toString();
		List<String> entries = getData().getStringList(path);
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
		flushRestoreSave();
		plugin.getServerDataFile().reloadData();
	}

	/**
	 * Save data.
	 */
	public synchronized void saveData() {
		plugin.getServerDataFile().saveData();
		restoreSavePending = false;
	}

	// Bound the delay even when owner lookups finish over several ticks.
	public synchronized void queueRestoreSave() {
		if (restoreSavePending) return;
		restoreSavePending = true;
		try {
			plugin.getBukkitScheduler().runTaskLater(plugin, this::flushRestoreSave, 1, TimeUnit.SECONDS);
		} catch (RuntimeException failure) {
			flushRestoreSave();
			throw failure;
		}
	}

	public synchronized void flushRestoreSave() {
		if (restoreSavePending) saveData();
	}

	public void setPerkExperation(Perk perk, long time) {
		setPerkExperation(perk, time, false);
	}

	public void setPerkExperation(Perk perk, long time, boolean restoring) {
		getData().set("Experation." + perk.getPerk(), time);
		if (restoring) queueRestoreSave();
		else saveData();
	}

	public void saveOfflinePerk(Perk perk) {
		String path = "OfflinePerk." + perk.getActivater().getUUID() + "." + perk.getPerk();
		// Use the grant's own deadline. The shared record may belong to another grant of the
		// same perk, and an offline owner's data cannot be read during shutdown.
		long deadline = perk.isLastForever() ? -1 : perk.getActiveDeadline();
		long saved = getData().getLong(path + ".Experiaton");
		// Duplicate grants share this record, so keep the one that lasts longest.
		if (saved == -1 || (deadline != -1 && saved > deadline)) return;
		getData().set(path + ".Recipients", perk.isOnlyGiveOnce() ? perk.restartRecipients() : null);
		getData().set(path + ".Experiaton", deadline);
	}

}
