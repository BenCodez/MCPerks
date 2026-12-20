package com.bencodez.mcperks.listeners;

import java.util.ArrayList;
import java.util.concurrent.ConcurrentHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.Objects;
import java.util.function.Consumer;
import java.util.function.IntUnaryOperator;
import java.util.UUID;

import org.bukkit.GameMode;
import org.bukkit.Material;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.block.BlockState;
import org.bukkit.block.data.Ageable;
import org.bukkit.block.data.BlockData;
import org.bukkit.entity.Item;
import org.bukkit.entity.Player;
import org.bukkit.event.Event;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockCanBuildEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.block.BlockDropItemEvent;
import org.bukkit.event.player.PlayerChangedWorldEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;

import com.bencodez.mcperks.MCPerksMain;
import com.bencodez.mcperks.effects.AutoPlant;
import com.bencodez.mcperks.effects.FarmerEffect;
import com.bencodez.mcperks.effects.FortuneEffect;
import com.bencodez.mcperks.perk.Effect;
import com.bencodez.mcperks.perk.Perk;
import com.bencodez.mcperks.scheduling.OwnerTasks;

public final class RightClickHarvest implements Listener {
    private static final boolean NATIVE_BREAK = hasNativeBreak();
    private final MCPerksMain plugin;
    private final Map<UUID, Harvest> pending = new ConcurrentHashMap<>();
    private final Map<Block, Harvest> breaking = new ConcurrentHashMap<>();

    private record Bonus(Perk perk, Effect effect, IntUnaryOperator increase) {}

    private static final class Harvest {
        private final Player player;
        private final ItemStack tool;
        private final Material crop;
        private final List<Bonus> bonuses = new ArrayList<>();
        private BlockBreakEvent breakEvent;
        private BlockDropItemEvent dropEvent;
        private BlockDropItemEvent deferredDropEvent;
        private Consumer<List<Item>> deferredDropHandler;
        private boolean nativeBreak;
        private boolean ambiguousEvents;
        private BlockPlaceEvent placeEvent;

        private Harvest(Player player, ItemStack tool, Material crop) {
            this.player = player;
            this.tool = tool;
            this.crop = crop;
        }
    }

    public RightClickHarvest(MCPerksMain plugin) {
        this.plugin = plugin;
    }

    private static boolean hasNativeBreak() {
        try {
            Player.class.getMethod("breakBlock", Block.class);
            Block.class.getMethod("canPlace", BlockData.class);
            return true;
        } catch (NoSuchMethodException unsupported) {
            return false;
        }
    }

    /** Only this exact synthetic notification is excluded from placement-hand effects. */
    private void notifyReplant(BlockPlaceEvent event) {
        Player player = event.getPlayer();
        String key = "MCPerks.ReplantValidation";
        var previous = player.getMetadata(key).stream()
                .filter(value -> value.getOwningPlugin() == plugin).findFirst().orElse(null);
        player.setMetadata(key, new org.bukkit.metadata.FixedMetadataValue(plugin, event));
        try {
            plugin.getServer().getPluginManager().callEvent(event);
        } finally {
            player.removeMetadata(key, plugin);
            if (previous != null) player.setMetadata(key, previous);
        }
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onInteract(PlayerInteractEvent event) {
        Block block = event.getClickedBlock();
        if (!NATIVE_BREAK || event.getAction() != Action.RIGHT_CLICK_BLOCK
                || event.getHand() != EquipmentSlot.HAND || block == null || !allowed(event)
                || breaking.containsKey(block)) return;

        Player player = event.getPlayer();
        UUID uuid = player.getUniqueId();
        if (pending.containsKey(uuid) || !nearby(player, block)
                || player.getGameMode() != GameMode.SURVIVAL) return;
        if (!(block.getBlockData() instanceof Ageable crop) || crop.getAge() != crop.getMaximumAge()) return;
        Material seed = AutoPlant.seedFor(crop.getMaterial());
        if (seed == null) return;

        PlayerInventory inventory = player.getInventory();
        int heldSlot = inventory.getHeldItemSlot();
        ItemStack tool = inventory.getItemInMainHand().clone();
        Perk perk = plugin.getPerkHandler().getActivePerks().stream()
                .filter(candidate -> harvestAllowed(candidate, player, block, tool, crop.getMaterial()))
                .findFirst().orElse(null);
        if (perk == null) return;

        int seedSlot = seedSlot(inventory, seed);
        if (seedSlot < 0) return;
        ItemStack seedBefore = inventory.getItem(seedSlot).clone();
        Harvest harvest = new Harvest(player, tool, crop.getMaterial());
        if (pending.putIfAbsent(uuid, harvest) != null) return;
        Runnable retire = () -> pending.remove(uuid, harvest);
        OwnerTasks.later(plugin, player, () -> {
            try {
                if (!current(harvest, perk, block) || !allowed(event) || !crop.equals(block.getBlockData())
                        || heldSlot != inventory.getHeldItemSlot()
                        || !tool.equals(inventory.getItemInMainHand())
                        || !seedBefore.equals(inventory.getItem(seedSlot))) return;

                var replant = (Ageable) crop.clone();
                replant.setAge(0);
                if (!block.canPlace(replant)) return;
                if (breaking.putIfAbsent(block, harvest) != null) return;
                try {
                    harvest.nativeBreak = true;
                    boolean broken;
                    try {
                        broken = player.breakBlock(block);
                    } finally {
                        harvest.nativeBreak = false;
                    }
                    if (!broken || harvest.ambiguousEvents || !current(harvest, perk, block)) return;
                    if (block.isEmpty() && seedBefore.equals(inventory.getItem(seedSlot))) {
                        replant(harvest, perk, block, replant, inventory, seedSlot, seedBefore);
                    }
                    // Pickup can merge into the replant seed slot, so finish it after the replant.
                    if (current(harvest, perk, block)) finishDrops(harvest, perk, block);
                } finally {
                    breaking.remove(block, harvest);
                }
            } finally {
                retire.run();
            }
        }, retire, 1);
    }

    private void replant(Harvest harvest, Perk perk, Block block, Ageable replant, PlayerInventory inventory,
            int seedSlot, ItemStack seedBefore) {
        Player player = harvest.player;
        BlockCanBuildEvent build = new BlockCanBuildEvent(block, player, replant, block.canPlace(replant));
        plugin.getServer().getPluginManager().callEvent(build);
        if (!build.isBuildable() || !block.canPlace(replant) || !block.isEmpty()
                || !current(harvest, perk, block) || !seedBefore.equals(inventory.getItem(seedSlot))) return;

        BlockState replaced = block.getState();
        ItemStack remainder = seedBefore.clone();
        remainder.setAmount(remainder.getAmount() - 1);
        ItemStack remainingSlot = remainder.getAmount() == 0 ? null : remainder;
        ItemStack placedSeed = seedBefore.clone();
        placedSeed.setAmount(1);
        // Callbacks can see and remove the tentative crop. Debit after native harvest
        // succeeds, then restore the item only when we can undo the tentative placement.
        inventory.setItem(seedSlot, remainingSlot);
        boolean planted = false;
        try {
            block.setBlockData(replant, false);
            BlockPlaceEvent place = new BlockPlaceEvent(block, replaced, block.getRelative(BlockFace.DOWN),
                    placedSeed.clone(), player, true, EquipmentSlot.HAND);
            harvest.placeEvent = place;
            notifyReplant(place);
            planted = !place.isCancelled() && place.canBuild() && current(harvest, perk, block)
                    && replant.equals(block.getBlockData()) && block.canPlace(replant);
        } finally {
            // Bukkit cannot distinguish an edited sprout from a replacement of the same crop.
            // Preserve any observable change made by a listener.
            if (!planted && replant.equals(block.getBlockData()) && replaced.update(true, false)) {
                if (!player.isOnline() || plugin.getServer().getPlayer(player.getUniqueId()) != player) {
                    block.getWorld().dropItemNaturally(block.getLocation(), placedSeed);
                } else if (Objects.equals(remainingSlot, inventory.getItem(seedSlot))) {
                    inventory.setItem(seedSlot, seedBefore);
                } else {
                    for (ItemStack overflow : inventory.addItem(placedSeed).values()) {
                        block.getWorld().dropItemNaturally(block.getLocation(), overflow);
                    }
                }
            }
        }
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void guardBreak(BlockBreakEvent event) {
        Harvest harvest = breaking.get(event.getBlock());
        if (harvest == null) return;
        if (!harvest.nativeBreak || harvest.player != event.getPlayer() || harvest.breakEvent != null) {
            if (harvest.nativeBreak) harvest.ambiguousEvents = true;
            event.setCancelled(true);
            return;
        }
        harvest.breakEvent = event;
    }

    // Crop-specific bonuses wait for confirmed native drops. AutoPlant and the
    // area miner would mutate the target before native harvest finishes.
    boolean handleBreak(BlockBreakEvent event) {
        if (!breaking.containsKey(event.getBlock())) return false;
        var config = plugin.getConfigFile();
        return handleBreak(event, config == null ? Set.of()
                : config.getPrecisionSuppressedEffects(event.getPlayer().isSneaking()));
    }

    boolean handleBreak(BlockBreakEvent event, Set<Effect> suppressed) {
        Block block = event.getBlock();
        Harvest harvest = breaking.get(block);
        if (harvest == null) return false;
        if (harvest.breakEvent != event) return true;
        for (Perk perk : plugin.getPerkHandler().getActivePerks()) {
            if (!suppressed.contains(Effect.Farmer) && eligible(perk, harvest.player, block, Effect.Farmer)) {
                FarmerEffect farmer = new FarmerEffect(perk);
                if (farmer.isFarmable(block)) harvest.bonuses.add(new Bonus(perk, Effect.Farmer, farmer::increaseDrops));
            }
            if (!suppressed.contains(Effect.Fortune) && !block.hasMetadata("Placed")
                    && eligible(perk, harvest.player, block, Effect.Fortune)) {
                FortuneEffect fortune = new FortuneEffect(perk);
                if (fortune.isWhiteListed(block)) harvest.bonuses.add(new Bonus(perk, Effect.Fortune, fortune::increaseDrops));
            }
        }
        return true;
    }

    // Keep the native event open so later protection callbacks can veto the drop.
    boolean deferDropHandling(BlockDropItemEvent event, Consumer<List<Item>> handler) {
        Harvest harvest = breaking.get(event.getBlock());
        if (harvest == null || !harvest.nativeBreak || harvest.player != event.getPlayer()) return false;
        if (harvest.deferredDropEvent != null && harvest.deferredDropEvent != event) harvest.ambiguousEvents = true;
        harvest.deferredDropEvent = event;
        harvest.deferredDropHandler = handler;
        return true;
    }

    private void finishDrops(Harvest harvest, Perk harvestPerk, Block block) {
        BlockDropItemEvent drops = harvest.dropEvent;
        if (drops == null || drops.isCancelled() || !harvest.breakEvent.isDropItems()
                || harvest.breakEvent.isCancelled()) return;

        boolean deferred = harvest.deferredDropEvent == drops;
        if (!deferred && harvest.bonuses.isEmpty()) return;
        List<Item> spawned = drops.getItems().stream().filter(Item::isValid).toList();
        List<ItemStack> items = spawned.stream().map(item -> item.getItemStack().clone()).toList();
        if (deferred) harvest.deferredDropHandler.accept(spawned);
        for (Bonus bonus : harvest.bonuses) {
            for (ItemStack item : items) {
                if (!current(harvest, harvestPerk, block)) return;
                if (!active(bonus.perk(), harvest.player, block, bonus.effect())) break;
                int amount = bonus.increase().applyAsInt(item.getAmount());
                if (amount > 0) {
                    ItemStack extra = item.clone();
                    extra.setAmount(amount);
                    block.getWorld().dropItemNaturally(block.getLocation(), extra);
                }
            }
        }
    }

    boolean isReplant(BlockPlaceEvent event) {
        Harvest harvest = breaking.get(event.getBlock());
        return harvest != null && harvest.placeEvent == event;
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onDrops(BlockDropItemEvent event) {
        Harvest harvest = breaking.get(event.getBlock());
        if (harvest != null && harvest.nativeBreak && harvest.breakEvent != null
                && harvest.player == event.getPlayer()
                && harvest.breakEvent.isDropItems() && !harvest.breakEvent.isCancelled()) {
            if (harvest.dropEvent != null) harvest.ambiguousEvents = true;
            harvest.dropEvent = event;
        }
    }

    private boolean current(Harvest harvest, Perk perk, Block block) {
        Player player = harvest.player;
        UUID uuid = player.getUniqueId();
        return pending.get(uuid) == harvest && plugin.isEnabled() && player.isOnline()
                && player.getGameMode() == GameMode.SURVIVAL && nearby(player, block)
                && hasGrant(perk)
                && harvestAllowed(perk, player, block, harvest.tool, harvest.crop);
    }

    private boolean harvestAllowed(Perk grant, Player player, Block block, ItemStack tool, Material crop) {
        if (!grant.isActiveAt(System.currentTimeMillis())
                || !grant.getEffectedPlayers().contains(player.getUniqueId().toString())) return false;

        // Active grants retain their deadlines across a reload. Restrictions come from
        // the current definition, evaluated against the originally admitted tool and crop.
        Perk definition = plugin.getPerkHandler().getPerk(grant.getPerk());
        return definition != null && definition.isEnabled() && definition.hasEffect(Effect.RightClickHarvest)
                && definition.isNotInDisabledWorld(block.getWorld().getName())
                && AutoPlant.allows(definition, tool, crop);
    }

    private boolean active(Perk perk, Player player, Block block, Effect effect) {
        return hasGrant(perk) && eligible(perk, player, block, effect);
    }

    private boolean hasGrant(Perk perk) {
        return plugin.getPerkHandler().getActivePerks().stream().anyMatch(active -> active == perk);
    }

    static boolean eligible(Perk perk, Player player, Block block, Effect effect) {
        return perk.hasEffect(effect) && perk.isActiveAt(System.currentTimeMillis())
                && perk.getEffectedPlayers().contains(player.getUniqueId().toString())
                && perk.isNotInDisabledWorld(block.getWorld().getName());
    }

    private static boolean nearby(Player player, Block block) {
        return player.getWorld() == block.getWorld()
                && block.getWorld().isChunkLoaded(block.getX() >> 4, block.getZ() >> 4)
                && player.getEyeLocation().distanceSquared(block.getLocation().add(0.5, 0.5, 0.5)) <= 36;
    }

    private static boolean allowed(PlayerInteractEvent event) {
        return event.useInteractedBlock() != Event.Result.DENY && event.useItemInHand() != Event.Result.DENY;
    }

    private static int seedSlot(PlayerInventory inventory, Material seed) {
        ItemStack[] storage = inventory.getStorageContents();
        for (int slot = 0; slot < storage.length; slot++) {
            ItemStack item = storage[slot];
            if (item != null && item.getType() == seed && item.getAmount() > 0 && !item.hasItemMeta()) return slot;
        }
        return -1;
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        pending.remove(event.getPlayer().getUniqueId());
    }

    @EventHandler
    public void onWorldChange(PlayerChangedWorldEvent event) {
        pending.remove(event.getPlayer().getUniqueId());
    }

    public void invalidate() {
        pending.clear();
    }
}
