package com.bencodez.mcperks.listeners;

import org.bukkit.Material;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;

/** A one-shot whole-stack transfer, captured and executed on the player owner. */
final class RefillPlan {
    private final PlayerInventory inventory;
    private final int destination, source, selected;
    private final ItemStack sourceBefore;
    private boolean applied;

    private RefillPlan(PlayerInventory inventory, int destination, int source) {
        this.inventory = inventory;
        this.destination = destination;
        this.source = source;
        selected = inventory.getHeldItemSlot();
        sourceBefore = inventory.getItem(source).clone();
    }

    static RefillPlan capture(PlayerInventory inventory, EquipmentSlot hand, ItemStack placed) {
        if (placed == null || placed.getType() == Material.AIR || placed.getAmount() != 1
                || hand != EquipmentSlot.HAND && hand != EquipmentSlot.OFF_HAND) return null;
        int destination = hand == EquipmentSlot.OFF_HAND ? 40 : inventory.getHeldItemSlot();
        for (int slot = 0; slot < 36; slot++) {
            ItemStack item = inventory.getItem(slot);
            if (slot != destination && item != null && item.getAmount() > 0 && item.isSimilar(placed))
                return new RefillPlan(inventory, destination, slot);
        }
        return null;
    }

    PlayerInventory inventory() { return inventory; }

    boolean apply() {
        if (applied || inventory.getHeldItemSlot() != selected) return false;
        ItemStack held = inventory.getItem(destination), item = inventory.getItem(source);
        if (held != null && held.getType() != Material.AIR && held.getAmount() > 0) return false;
        if (!sourceBefore.equals(item)) return false;
        // No event or asynchronous operation occurs between these ordinary owner-thread writes.
        ItemStack replacement = item.clone();
        inventory.setItem(source, null);
        inventory.setItem(destination, replacement);
        applied = true;
        return true;
    }
}
