/*
 *
 */
package com.bencodez.mcperks.effects;

import java.util.List;
import java.util.Map.Entry;

import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Statistic;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.enchantments.EnchantmentTarget;
import org.bukkit.entity.Player;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.metadata.FixedMetadataValue;

import com.bencodez.advancedcore.api.misc.PlayerManager;
import com.bencodez.mcperks.MCPerksMain;
import com.bencodez.mcperks.perk.Effect;
import com.bencodez.mcperks.perk.Perk;
import com.bencodez.simpleapi.array.ArrayUtils;

// TODO: Auto-generated Javadoc
/**
 * The Class DoubleExperienceEffect.
 */
public class IncreaseMiningArea {

	@SuppressWarnings("deprecation")
	public IncreaseMiningArea(MCPerksMain plugin, BlockBreakEvent event, Perk perk, Player p, double range,
			BlockFace face) {
		ItemStack itemInHand = p.getInventory().getItemInMainHand();
		if (!perk.getWhitelistedTools().isEmpty()) {
			if (!perk.getWhitelistedTools().contains(itemInHand.getType())) {
				return;
			}
		}
		if (perk.getRequiredEnchants().size() > 0) {
			for (Entry<String, Integer> enchants : perk.getRequiredEnchants().entrySet()) {
				if (itemInHand.getEnchantmentLevel(
						Enchantment.getByKey(NamespacedKey.minecraft(enchants.getKey()))) != enchants.getValue()) {
					return;
				}
			}
		}
		if (!perk.getWhitelistedBlocks().isEmpty()) {
			if (!perk.getWhitelistedBlocks().contains(event.getBlock().getType())) {
				return;
			}
		}
		if (perk.getBlacklistedBlocks().contains(event.getBlock().getType())) {
			return;
		}
		boolean xdirection = false;
		boolean vertical = false;
		float pitch = p.getLocation().getPitch();
		if (pitch > 60 || pitch < -60) {
			vertical = true;
		}
		if (!vertical) {
			switch (face) {
			case EAST:
				xdirection = false;
				break;
			case NORTH:
				xdirection = true;
				break;
			case SOUTH:
				xdirection = true;
				break;
			case WEST:
				xdirection = false;
				break;
			case UP:
				vertical = true;
				break;
			case DOWN:
				vertical = true;
				break;
			default:
				break;
			}
		}

		int numberOfBlocks = 0;

		Material type = event.getBlock().getType();

		if (vertical) {
			for (int x = (int) (event.getBlock().getX() - range); x <= event.getBlock().getX() + range; x++) {
				for (int z = (int) (event.getBlock().getZ() - range); z <= event.getBlock().getZ() + range; z++) {
					Block b = event.getBlock().getWorld().getBlockAt(x, event.getBlock().getY(), z);
					boolean canBreak = true;
					if (!perk.getWhitelistedBlocks().isEmpty()) {
						if (!perk.getWhitelistedBlocks().contains(b.getType())) {
							canBreak = false;
						}
					}
					if (perk.getBlacklistedBlocks().contains(b.getType())) {
						canBreak = false;
					}
					if (canBreak && !b.getType().equals(Material.BEDROCK) && canBreakBlock(p, b, plugin)) {
						if (plugin.getPerkHandler().effectActive(Effect.AutoPickupItems, p.getUniqueId().toString(),
								p.getWorld().getName())) {
							plugin.getMcperksUserManager().getMCPerksUser(p).giveItems(
									ArrayUtils.convertItems(b.getDrops(p.getInventory().getItemInMainHand())));
							b.setType(Material.AIR);
						} else {
							b.breakNaturally(itemInHand);

						}
						numberOfBlocks++;
					}
				}
			}
		} else {
			if (xdirection) {
				for (int x = (int) (event.getBlock().getX() - range); x <= event.getBlock().getX() + range; x++) {
					for (int y = (int) (event.getBlock().getY() - range); y <= event.getBlock().getY() + range; y++) {
						Block b = event.getBlock().getWorld().getBlockAt(x, y, event.getBlock().getZ());
						boolean canBreak = true;
						if (!perk.getWhitelistedBlocks().isEmpty()) {
							if (!perk.getWhitelistedBlocks().contains(b.getType())) {
								canBreak = false;
							}
						}
						if (perk.getBlacklistedBlocks().contains(b.getType())) {
							canBreak = false;
						}
						if (canBreak && !b.getType().equals(Material.BEDROCK) && canBreakBlock(p, b, plugin)) {
							if (plugin.getPerkHandler().effectActive(Effect.AutoPickupItems, p.getUniqueId().toString(),
									p.getWorld().getName())) {
								plugin.getMcperksUserManager().getMCPerksUser(p).giveItems(
										ArrayUtils.convertItems(b.getDrops(p.getInventory().getItemInMainHand())));
								b.setType(Material.AIR);
							} else {
								b.breakNaturally(itemInHand);
							}
							numberOfBlocks++;
						}
					}
				}
			} else {
				for (int z = (int) (event.getBlock().getZ() - range); z <= event.getBlock().getZ() + range; z++) {
					for (int y = (int) (event.getBlock().getY() - range); y <= event.getBlock().getY() + range; y++) {
						Block b = event.getBlock().getWorld().getBlockAt(event.getBlock().getX(), y, z);
						boolean canBreak = true;
						if (!perk.getWhitelistedBlocks().isEmpty()) {
							if (!perk.getWhitelistedBlocks().contains(b.getType())) {
								canBreak = false;
							}
						}
						if (perk.getBlacklistedBlocks().contains(b.getType())) {
							canBreak = false;
						}
						if (canBreak && !b.getType().equals(Material.BEDROCK) && canBreakBlock(p, b, plugin)) {
							if (plugin.getPerkHandler().effectActive(Effect.AutoPickupItems, p.getUniqueId().toString(),
									p.getWorld().getName())) {
								plugin.getMcperksUserManager().getMCPerksUser(p).giveItems(
										ArrayUtils.convertItems(b.getDrops(p.getInventory().getItemInMainHand())));
								b.setType(Material.AIR);
							} else {
								b.breakNaturally(itemInHand);

							}
							numberOfBlocks++;
						}
					}
				}
			}
		}

		if (numberOfBlocks > 0) {
			plugin.debug("Adding stats " + type + " " + p.getStatistic(Statistic.MINE_BLOCK, type));
			p.setStatistic(Statistic.MINE_BLOCK, type, p.getStatistic(Statistic.MINE_BLOCK, type) + numberOfBlocks);
			plugin.debug("New stats " + type + " " + p.getStatistic(Statistic.MINE_BLOCK, type));
		}

		if (EnchantmentTarget.TOOL.includes(itemInHand)) {
			PlayerManager.getInstance().damageItemInHand(p, numberOfBlocks);
		}
	}

	public boolean canBreakBlock(Player p, Block b, MCPerksMain plugin) {
		BlockBreakEvent block = new BlockBreakEvent(b, p);
		List<BlockBreakEvent> validations = MCPerksMain.plugin.getEffectHandler().getBlockBreakEvents();
		validations.add(block);
		try {
			b.setMetadata("blockbreakevent-ignore", new FixedMetadataValue(plugin, true));
			Bukkit.getPluginManager().callEvent(block);
			return !block.isCancelled();
		} finally {
			// Cancelled validations skip the normal ignoreCancelled listener.
			validations.remove(block);
			b.removeMetadata("blockbreakevent-ignore", plugin);
		}
	}

}
