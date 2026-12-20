package com.bencodez.mcperks.perk;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.UUID;

import org.bukkit.attribute.AttributeModifier;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.player.PlayerInteractEvent;

import com.bencodez.mcperks.MCPerksMain;
import com.bencodez.mcperks.userapi.MCPerksUser;
import com.bencodez.mcperks.version.Pre121VersionHandle;

import lombok.Getter;

public class EffectHandler implements Listener {

	private MCPerksMain plugin;
	final GrantModifiers grants = new GrantModifiers();

	public void reconcileModifiers(org.bukkit.entity.Player player) {
		grants.reconcile(plugin, player);
	}

	public void disconnectModifiers(org.bukkit.entity.Player player) {
		grants.disconnect(player);
	}

	public void updateModifiers(Perk perk, org.bukkit.entity.Player player, boolean add) {
		for (Effect effect : perk.getEffects()) {
			if (GrantModifiers.manages(effect)) {
				grants.dispatch(plugin, perk, effect, List.of(player.getUniqueId().toString()), add);
			}
		}
	}

	public void shutdownModifiers() {
		grants.shutdown(plugin);
	}

	// private HashMap<Effect, ArrayList<String>> effectedPlayers = new
	// HashMap<Effect, ArrayList<String>>();

	/*
	 * public HashMap<Effect, ArrayList<String>> getEffectedPlayers() { return
	 * effectedPlayers; } public void setEffectedPlayers(HashMap<Effect,
	 * ArrayList<String>> effectedPlayers) { this.effectedPlayers = effectedPlayers;
	 * }
	 */

	public EffectHandler(MCPerksMain plugin) {
		this.plugin = plugin;
	}

	@Getter
	private List<String> activeAttributes = Collections.synchronizedList(new ArrayList<String>());

	@Getter
	private List<BlockBreakEvent> blockBreakEvents = Collections.synchronizedList(new ArrayList<BlockBreakEvent>());

	@Getter
	private List<PlayerInteractEvent> playerInteractEvents = Collections
			.synchronizedList(new ArrayList<PlayerInteractEvent>());

	public void activate(Perk perk, MCPerksUser user) {
		ArrayList<String> recipients = perk.dispatchRecipients();
		for (Effect effect : perk.nextActivationEffects()) {
			effect.runEffect(plugin, perk, user, recipients);
		}
		if (!perk.isTimed() && !perk.isLastForever()) {
			// deactivate(perk);
		}
	}

	/**
	 * @param uuid uuid
	 * @return the flyWorlds
	 */
	public ArrayList<String> getFlyWorlds(String uuid) {
		for (Perk perk : plugin.getPerkHandler().getActivePerks()) {
			if (perk.getEffects().contains(Effect.Fly) && perk.getEffectedPlayers().contains(uuid)) {
				return perk.getFlyWorlds();
			}
		}
		return new ArrayList<String>();
	}

	public void add(UUID u) {
		activeAttributes.add(u.toString());
	}

	@SuppressWarnings("removal")
	public boolean isActive(AttributeModifier attribute) {
		if (plugin.getConfigFile().getForceClearModifiers()) {
			return true;
		}
		if (plugin.getVersionHandle().isAttribute(plugin, attribute)) {
			return true;
		}
		if (plugin.getVersionHandle() instanceof Pre121VersionHandle) {
			if (activeAttributes.contains(attribute.getUniqueId().toString())) {
				return true;
			}
		}
		return false;
	}

	public void remove(UUID string) {
		for (int i = activeAttributes.size() - 1; i >= 0; i--) {
			if (activeAttributes.get(i).equals(string.toString())) {
				activeAttributes.remove(i);
				return;
			}
		}
	}

	@Getter
	private HashMap<String, HashMap<Effect, Perk>> offlineEffects = new HashMap<String, HashMap<Effect, Perk>>();

	public void addOfflineCheck(Perk p, String uuid, Effect effect) {
		if (offlineEffects.containsKey(uuid)) {
			HashMap<Effect, Perk> effects = offlineEffects.get(uuid);
			effects.put(effect, p);
			offlineEffects.put(uuid, effects);
		} else {
			HashMap<Effect, Perk> effects = new HashMap<Effect, Perk>();
			effects.put(effect, p);
			offlineEffects.put(uuid, effects);
		}
	}

}
