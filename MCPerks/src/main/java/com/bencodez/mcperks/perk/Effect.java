package com.bencodez.mcperks.perk;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Set;
import java.util.UUID;

import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.potion.PotionEffectType;

import com.bencodez.advancedcore.api.misc.MiscUtils;
import com.bencodez.advancedcore.api.rewards.RewardBuilder;
import com.bencodez.mcperks.MCPerksMain;
import com.bencodez.mcperks.configs.ConfigPerks;
import com.bencodez.mcperks.effects.FlyEffect;
import com.bencodez.mcperks.effects.PotionEffect;
import com.bencodez.mcperks.userapi.MCPerksUser;

import lombok.Getter;
import lombok.Setter;

public enum Effect {

	IncreaseMobDrops,

	CureHunger,

	Florist,

	UnderWaterFlorist,

	CureSpells,

	DoubleExperience,

	Farmer,

	FireWalker,

	Fortune,

	HeadDropper,

	HealAll,

	McmmoXP,

	NoFallDamage,

	Protection,

	WaterBreathing,

	Fly,

	Potions,

	DisablePVP,

	Rewards,

	God,

	DoubleJump,

	DoubleJumpUp,

	Commands,

	IncreaseMaxHealth,

	MoveSpeed,

	IncreaseStrength,

	IncreaseLuck,

	IncreaseMiningArea,

	BoneMealAura,

	TempPermission,

	FlyBoost,

	NoItemDamage,

	NoHunger,

	KeepInv,

	AutoPickupItems,

	AutoBlockRefill,

	TreeHarvest,

	AutoPlant,
	RightClickHarvest,

	InstantSmelt,

	GlobalCommands,

	RandomToolRepair,

	ToolRepair,

	ArmorRepair,

	RandomArmorRepair,

	AllRepair,

	RandomAllRepair,

	VeinMining;

	public static Effect fromString(String str) {
		for (Effect eff : values()) {
			if (eff.toString().equalsIgnoreCase(str)) {
				return eff;
			}
		}
		return null;
	}

	@SuppressWarnings({ "deprecation", "removal" })
	public void removeEffect(MCPerksMain plugin, Perk perk, ArrayList<String> players1) {
		if (GrantModifiers.manages(this)) {
			plugin.getEffectHandler().grants.dispatch(plugin, perk, this, players1, false);
			return;
		}
		ArrayList<Player> players = new ArrayList<Player>();
		for (String uuid : players1) {
			Player player = Bukkit.getPlayer(UUID.fromString(uuid));
			if (player != null) {
				players.add(player);
			} else {
				MCPerksMain.plugin.getEffectHandler().addOfflineCheck(perk, uuid, this);
			}
		}

		switch (this) {
		case Fly:
			new FlyEffect().disableFly(perk.getFlyWorlds(), players);
			break;
		case Potions:
			for (Player p : players) {
				for (String potion : perk.getPotions()) {
					try {
						if (p.hasPotionEffect(PotionEffectType.getByName(potion))) {
							Bukkit.getScheduler().runTask(MCPerksMain.plugin, new Runnable() {

								@Override
								public void run() {
									p.removePotionEffect(PotionEffectType.getByName(potion));
								}
							});

						}
					} catch (Exception e) {
						e.printStackTrace();
					}
				}

			}
			break;
		case Commands:
			for (Player p : players) {
				HashMap<String, String> placeholders = new HashMap<String, String>();
				placeholders.put("player", p.getName());
				MiscUtils.getInstance().executeConsoleCommands(p, perk.getDisableCommands(), placeholders, false);
			}
			break;
		default:
			break;

		}
	}

	@Getter
	@Setter
	private double modifier = 1;

	@Getter
	@Setter
	private String permission = "";

	@SuppressWarnings("removal")
	public void runEffect(MCPerksMain plugin, Perk perk, MCPerksUser user, ArrayList<String> uuids) {
		if (GrantModifiers.manages(this)) {
			plugin.getEffectHandler().grants.dispatch(plugin, perk, this, uuids, true);
			return;
		}
		ArrayList<Player> players = new ArrayList<Player>();
		for (String uuid : uuids) {
			Player player = Bukkit.getPlayer(UUID.fromString(uuid));
			if (player != null) {
				players.add(player);
			}
		}
		switch (this) {
		case CureHunger:
			Bukkit.getScheduler().runTask(MCPerksMain.plugin, new Runnable() {

				@Override
				public void run() {
					for (Player player : players) {
						player.setFoodLevel(20);
					}
				}
			});
			break;
		case NoHunger:
			Bukkit.getScheduler().runTask(MCPerksMain.plugin, new Runnable() {

				@Override
				public void run() {
					for (Player player : players) {
						player.setFoodLevel(20);
					}
				}
			});
			break;
		case HealAll:
			Bukkit.getScheduler().runTask(MCPerksMain.plugin, new Runnable() {

				@Override
				public void run() {
					for (Player player : players) {
						player.setHealth(player
								.getAttribute(
										plugin.getVersionHandle().getAttribute("MAX_HEALTH", "GENERIC_MAX_HEALTH"))
								.getValue());
					}
				}
			});
			break;
		case CureSpells:
			for (Player player : players) {
				if (player.hasPotionEffect(PotionEffectType.BLINDNESS)) {
					player.removePotionEffect(PotionEffectType.BLINDNESS);
				}

				if (player.hasPotionEffect(MiscUtils.getInstance().getPotionType("NAUSEA", "CONFUSION"))) {
					player.removePotionEffect(MiscUtils.getInstance().getPotionType("NAUSEA", "CONFUSION"));
				}

				if (player.hasPotionEffect(MiscUtils.getInstance().getPotionType("INSTANT_DAMAGE", "HARM"))) {
					player.removePotionEffect(MiscUtils.getInstance().getPotionType("INSTANT_DAMAGE", "HARM"));
				}

				if (player.hasPotionEffect(PotionEffectType.POISON)) {
					player.removePotionEffect(PotionEffectType.POISON);
				}

				if (player.hasPotionEffect(MiscUtils.getInstance().getPotionType("SLOWNESS", "SLOW"))) {
					player.removePotionEffect(MiscUtils.getInstance().getPotionType("SLOWNESS", "SLOW"));
				}

				if (player.hasPotionEffect(MiscUtils.getInstance().getPotionType("MINING_FATIGUE", "SLOW_DIGGING"))) {
					player.removePotionEffect(MiscUtils.getInstance().getPotionType("MINING_FATIGUE", "SLOW_DIGGING"));
				}

				if (player.hasPotionEffect(PotionEffectType.WEAKNESS)) {
					player.removePotionEffect(PotionEffectType.WEAKNESS);
				}

				if (player.hasPotionEffect(PotionEffectType.WITHER)) {
					player.removePotionEffect(PotionEffectType.WITHER);
				}
			}
			break;
		case Fly:
			new FlyEffect().enableFly(perk.getFlyWorlds(), players);
			break;
		case Potions:
			Set<String> potions = perk.getPotions();
			if (potions != null) {
				for (String potion : potions) {
					new PotionEffect().giveEffect(potion, perk.getPotionDurations().get(potion),
							perk.getPotionAmplifiers().get(potion), players);
				}
			}

			break;
		case Rewards:
			for (Player p : players) {
				new RewardBuilder(ConfigPerks.getInstance().getData(perk.getPerk()),
						ConfigPerks.getInstance().getPerkRewardsPath(perk.getPerk()))
						.send(MCPerksMain.plugin.getMcperksUserManager().getMCPerksUser(p));

			}

			break;
		case Commands:
			for (Player p : players) {
				HashMap<String, String> placeholders = new HashMap<String, String>();
				placeholders.put("player", p.getName());
				MiscUtils.getInstance().executeConsoleCommands(p, perk.getCommands(), placeholders, false);
			}
			break;
		case GlobalCommands:
			HashMap<String, String> placeholders = new HashMap<String, String>();
			placeholders.put("player", perk.getActivater().getPlayerName());
			MiscUtils.getInstance().executeConsoleCommands(perk.getGlobalCommands(), placeholders, false);
			break;
		default:
			break;

		}
	}

	public boolean usesIncreasePercentage() {
		return isEffect(Effect.IncreaseMobDrops, Effect.DoubleExperience, Effect.Farmer, Effect.Fortune, Effect.McmmoXP,
				Effect.HeadDropper, Effect.IncreaseStrength, Effect.IncreaseMiningArea);
	}

	public boolean usesModifier() {
		return isEffect(Effect.IncreaseMobDrops, Effect.DoubleExperience, Effect.Farmer, Effect.Fortune, Effect.McmmoXP,
				Effect.HeadDropper, Effect.IncreaseStrength, Effect.Florist, Effect.UnderWaterFlorist,
				Effect.IncreaseMiningArea, Effect.RandomToolRepair, Effect.ToolRepair, Effect.RandomArmorRepair,
				Effect.RandomAllRepair, Effect.ArmorRepair, Effect.AllRepair);
	}

	public boolean isEffect(Effect... effects) {
		for (Effect effect : effects) {
			if (effect.equals(this)) {
				return true;
			}
		}
		return false;
	}
}
