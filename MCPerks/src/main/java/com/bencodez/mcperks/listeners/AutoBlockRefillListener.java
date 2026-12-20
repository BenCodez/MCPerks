package com.bencodez.mcperks.listeners;

import java.util.concurrent.atomic.AtomicLong;
import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.inventory.ItemStack;
import com.bencodez.mcperks.MCPerksMain;
import com.bencodez.mcperks.perk.Effect;
import com.bencodez.mcperks.perk.Perk;
import com.bencodez.mcperks.perk.PerkSystemType;
import com.bencodez.mcperks.scheduling.OwnerTasks;

/** Refills only after vanilla consumes the final placed item. No storage or accounting. */
public final class AutoBlockRefillListener implements Listener {
    private final MCPerksMain plugin;
    private final AtomicLong generation = new AtomicLong();

    public AutoBlockRefillListener(MCPerksMain plugin) { this.plugin = plugin; }

    /** Retire callbacks admitted before configuration/active perks are replaced. */
    public void reload() { generation.incrementAndGet(); }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void place(BlockPlaceEvent event) {
        long admitted = generation.get();
        Player player = event.getPlayer();
        if (event.isCancelled() || !event.canBuild() || player.getGameMode() != GameMode.SURVIVAL) return;
        for (var marker : player.getMetadata("MCPerks.ReplantValidation")) {
            if (marker.getOwningPlugin() == plugin && marker.value() == event) return;
        }
        ItemStack placed = event.getItemInHand().clone();
        Material block = event.getBlockPlaced().getType();
        Perk perk = eligible(player, placed, block, null);
        if (perk == null) return;
        RefillPlan plan = RefillPlan.capture(player.getInventory(), event.getHand(), placed);
        if (plan == null) return;
        var world = player.getWorld();
        OwnerTasks.later(plugin, player, () -> {
            if (generation.get() != admitted || event.isCancelled() || !event.canBuild()
                    || !player.isOnline() || Bukkit.getPlayer(player.getUniqueId()) != player
                    || player.getWorld() != world || player.getInventory() != plan.inventory()
                    || player.getGameMode() != GameMode.SURVIVAL
                    || eligible(player, placed, block, perk) == null) return;
            if (generation.get() == admitted) plan.apply();
        }, () -> {}, 1);
    }

    @SuppressWarnings("deprecation")
    private Perk eligible(Player player, ItemStack placed, Material block, Perk expected) {
        for (Perk perk : plugin.getPerkHandler().getActivePerks()) {
            if (expected != null && perk != expected) continue;
            Perk definition = plugin.getPerkHandler().getPerk(perk.getPerk());
            long deadline = perk.getActiveDeadline();
            if (definition == null || !definition.isEnabled() || !definition.hasEffect(Effect.AutoBlockRefill)
                    || !perk.isActive() || (deadline != -1 && deadline <= System.currentTimeMillis())
                    || !perk.hasEffect(Effect.AutoBlockRefill)
                    || !perk.getEffectedPlayers().contains(player.getUniqueId().toString())
                    || !definition.isNotInDisabledWorld(player.getWorld().getName())) continue;
            if (perk.getPerkType() == PerkSystemType.PERMISSION
                    && !player.hasPermission(perk.getPerkType().getPermissionRequired())) continue;
            if (!definition.getWhitelistedBlocks().isEmpty() && !definition.getWhitelistedBlocks().contains(block)) continue;
            if (definition.getBlacklistedBlocks().contains(block)) continue;
            if (!definition.getWhitelistedTools().isEmpty() && !definition.getWhitelistedTools().contains(placed.getType())) continue;
            boolean enchants = true;
            for (var requirement : definition.getRequiredEnchants().entrySet()) {
                Enchantment enchant;
                try { enchant = Enchantment.getByKey(NamespacedKey.minecraft(requirement.getKey())); }
                catch (IllegalArgumentException invalid) { enchants = false; break; }
                if (enchant == null || placed.getEnchantmentLevel(enchant) != requirement.getValue()) {
                    enchants = false; break;
                }
            }
            if (enchants) return perk;
        }
        return null;
    }
}
