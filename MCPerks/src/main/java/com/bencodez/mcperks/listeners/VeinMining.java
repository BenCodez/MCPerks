package com.bencodez.mcperks.listeners;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.HashSet;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;

import org.bukkit.GameMode;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.entity.Player;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockDropItemEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.Damageable;

import com.bencodez.mcperks.MCPerksMain;
import com.bencodez.mcperks.perk.Effect;
import com.bencodez.mcperks.perk.Perk;
import com.bencodez.mcperks.perk.VeinOptions;
import com.bencodez.mcperks.scheduling.OwnerTasks;

final class VeinMining {
    private static final boolean NATIVE_BREAK_AVAILABLE = hasNativeBreak();
    private static final int MAX_ACTIVE_VEINS = 16;
    private static final int CHECKS_PER_TICK = 12;

    private final MCPerksMain plugin;
    private final Map<UUID, Vein> pending = new ConcurrentHashMap<>();
    private volatile NativeBreak nativeBreak;
    private volatile ReloadState reloadState = new ReloadState(0);

    private record ReloadState(int inFlight) {}

    private record NativeBreak(UUID player, Thread owner, CompletableFuture<Void> finished) {}

    VeinMining(MCPerksMain plugin) {
        this.plugin = plugin;
    }

    private static boolean hasNativeBreak() {
        try {
            Player.class.getMethod("breakBlock", Block.class);
            World.class.getMethod("getMinHeight");
            Block.class.getMethod("isPreferredTool", ItemStack.class);
            return true;
        } catch (NoSuchMethodException unavailable) {
            return false;
        }
    }

    boolean isNativeBreak(Player player) {
        NativeBreak active = nativeBreak;
        return active != null && active.player().equals(player.getUniqueId());
    }

    void beginReload() {
        NativeBreak active;
        synchronized (this) {
            reloadState = new ReloadState(reloadState.inFlight() + 1);
            active = nativeBreak;
        }
        // Wait outside the admission lock for a break that won the race.
        // A reload invoked by that break's own event callback is already on its owner.
        if (active != null && active.owner() != Thread.currentThread()) active.finished().join();
    }

    private synchronized boolean beginNativeBreak(UUID player, ReloadState admitted) {
        if (reloadState != admitted || nativeBreak != null) return false;
        nativeBreak = new NativeBreak(player, Thread.currentThread(), new CompletableFuture<>());
        return true;
    }

    private synchronized void endNativeBreak() {
        NativeBreak completed = nativeBreak;
        nativeBreak = null;
        completed.finished().complete(null);
    }

    synchronized void endReload() {
        reloadState = new ReloadState(reloadState.inFlight() - 1);
    }

    // The definition map is rebuilt off-thread. Share the short admission lock
    // with beginReload, so the lookup cannot overlap a reload.
    private synchronized Perk definition(Perk active, ReloadState admitted) {
        return reloadState == admitted && admitted.inFlight() == 0
                ? plugin.getPerkHandler().getPerk(active.getPerk()) : null;
    }

    void stop(Player player) {
        pending.remove(player.getUniqueId());
    }

    void admit(BlockBreakEvent event) {
        ReloadState admitted = reloadState;
        if (admitted.inFlight() != 0 || event.isCancelled() || !NATIVE_BREAK_AVAILABLE || plugin.getBukkitScheduler().getFoliaLib().isFolia()) return;
        Player player = event.getPlayer();
        Block origin = event.getBlock();
        Material ore = origin.getType();
        if ((!ore.name().endsWith("_ORE") && !ore.name().equals("ANCIENT_DEBRIS"))
                || origin.hasMetadata("Placed") || player.getGameMode() != GameMode.SURVIVAL
                || pending.size() >= MAX_ACTIVE_VEINS || pending.containsKey(player.getUniqueId())) return;

        var inventory = player.getInventory();
        ItemStack tool = inventory.getItemInMainHand();
        if (tool.getType() == Material.AIR || tool.getAmount() != 1 || !origin.isPreferredTool(tool)) return;
        for (Perk active : plugin.getPerkHandler().getActivePerks()) {
            if (!eligible(active, player)) continue;
            Perk definition = definition(active, admitted);
            if (definition == null || !definition.hasEffect(Effect.VeinMining)
                    || !definition.isNotInDisabledWorld(player.getWorld().getName())) continue;
            if (plugin.getConfigFile().getPrecisionSuppressedEffects(player.isSneaking()).contains(Effect.VeinMining)) return;
            VeinOptions options = definition.getVeinOptions();
            if (options.blocks() <= 1 || !options.allows(ore, tool.getType())
                    || !allowsMining(definition, ore, tool)) continue;
            Vein vein = new Vein(event, active, options, tool.clone(), inventory.getHeldItemSlot(), admitted);
            pending.put(player.getUniqueId(), vein);
            vein.schedule();
            return;
        }
    }

    void confirm(BlockDropItemEvent event) {
        Player player = event.getPlayer();
        Vein vein = pending.get(player.getUniqueId());
        Block block = event.getBlock();
        if (vein == null || reloadState != vein.admitted || event.getItems().isEmpty() || vein.player != player || vein.broken != 0 || vein.confirmed
                || vein.world != block.getWorld() || !vein.origin.equals(Position.of(block))
                || vein.ore != event.getBlockState().getType() || vein.event.isCancelled()
                || player.getInventory().getHeldItemSlot() != vein.slot) return;
        ItemStack tool = player.getInventory().getItemInMainHand();
        if (sameTool(vein.tool, tool, 1)) {
            vein.tool = tool.clone();
            vein.confirmed = true;
        }
    }

    private boolean eligible(Perk perk, Player player) {
        if (!perk.hasEffect(Effect.VeinMining)
                || !perk.getEffectedPlayers().contains(player.getUniqueId().toString())
                || !perk.isNotInDisabledWorld(player.getWorld().getName())) return false;
        return perk.hasUnexpiredActivation(System.currentTimeMillis());
    }

    @SuppressWarnings("deprecation")
    private static boolean allowsMining(Perk perk, Material ore, ItemStack tool) {
        if ((!perk.getWhitelistedTools().isEmpty() && !perk.getWhitelistedTools().contains(tool.getType()))
                || (!perk.getWhitelistedBlocks().isEmpty() && !perk.getWhitelistedBlocks().contains(ore))
                || perk.getBlacklistedBlocks().contains(ore)) return false;
        for (var requirement : perk.getRequiredEnchants().entrySet()) {
            NamespacedKey key = NamespacedKey.fromString(requirement.getKey());
            Enchantment enchant = key == null ? null : Enchantment.getByKey(key);
            if (enchant == null || tool.getEnchantmentLevel(enchant) != requirement.getValue()) return false;
        }
        return true;
    }

    private static boolean sameTool(ItemStack expected, ItemStack current, int maxWear) {
        if (current.getType() != expected.getType() || current.getAmount() != 1) return false;
        var before = expected.getItemMeta();
        var after = current.getItemMeta();
        if (before instanceof Damageable previous && after instanceof Damageable updated) {
            int damage = updated.getDamage() - previous.getDamage();
            // Mending or a repair perk may lower the damage while the vein is running.
            if (damage > maxWear) return false;
            previous.setDamage(0);
            updated.setDamage(0);
        }
        return Objects.equals(before, after);
    }

    private record Position(int x, int y, int z) {
        static Position of(Block block) {
            return new Position(block.getX(), block.getY(), block.getZ());
        }

        boolean loaded(World world) {
            return y >= world.getMinHeight() && y < world.getMaxHeight() && world.isChunkLoaded(x >> 4, z >> 4);
        }

        Block block(World world) {
            return world.getBlockAt(x, y, z);
        }

        int distance(Position other) {
            return Math.abs(x - other.x) + Math.abs(y - other.y) + Math.abs(z - other.z);
        }
    }

    private final class Vein {
        private final Player player;
        private final UUID id;
        private final BlockBreakEvent event;
        private final World world;
        private final Position origin;
        private final Material ore;
        private final Perk perk;
        private final VeinOptions options;
        private final int slot;
        private final ReloadState admitted;
        private final Deque<Position> frontier = new ArrayDeque<>();
        private final Set<Position> seen = new HashSet<>();
        private ItemStack tool;
        private int broken;
        private boolean confirmed;

        Vein(BlockBreakEvent event, Perk perk, VeinOptions options, ItemStack tool, int slot, ReloadState admitted) {
            this.event = event;
            this.player = event.getPlayer();
            this.id = player.getUniqueId();
            Block block = event.getBlock();
            this.world = block.getWorld();
            this.origin = Position.of(block);
            this.ore = block.getType();
            this.perk = perk;
            this.options = options;
            this.tool = tool;
            this.slot = slot;
            this.admitted = admitted;
            seen.add(origin);
        }

        void schedule() {
            OwnerTasks.later(plugin, player, () -> {
                boolean more = false;
                try {
                    more = step();
                } finally {
                    if (more) schedule();
                    else finish();
                }
            }, this::finish, 1);
        }

        void finish() {
            pending.remove(id, this);
        }

        private boolean step() {
            if (!confirmed || reloadState != admitted || pending.get(id) != this || !player.isOnline() || player.getWorld() != world
                    || player.getGameMode() != GameMode.SURVIVAL || event.isCancelled()
                    || !plugin.getPerkHandler().getActivePerks().contains(perk) || !eligible(perk, player)
                    || player.getInventory().getHeldItemSlot() != slot) return false;

            ItemStack current = player.getInventory().getItemInMainHand();
            if (!tool.equals(current) && !sameTool(tool, current, 0)) return false;
            if (broken == 0) {
                if (!origin.loaded(world)) return false;
                Material remaining = origin.block(world).getType();
                if (remaining != Material.AIR && remaining != Material.CAVE_AIR && remaining != Material.VOID_AIR) {
                    return false;
                }
                broken = 1;
                expand(origin);
            }

            for (int checks = 0; checks < CHECKS_PER_TICK && !frontier.isEmpty(); checks++) {
                Position next = frontier.remove();
                if (!next.loaded(world)) continue;
                Block block = next.block(world);
                if (block.getType() != ore || block.hasMetadata("Placed")) continue;
                if (!block.isPreferredTool(current)
                        || player.getLocation().distanceSquared(block.getLocation()) > 16 * 16) return false;
                ItemStack before = current.clone();
                if (!beginNativeBreak(id, admitted)) return false;
                try {
                    if (!player.breakBlock(block)) return false;
                } finally {
                    endNativeBreak();
                }
                if (++broken >= options.blocks() || reloadState != admitted || pending.get(id) != this
                        || player.getInventory().getHeldItemSlot() != slot) return false;
                ItemStack after = player.getInventory().getItemInMainHand();
                if (!sameTool(before, after, 1)) return false;
                tool = after.clone();
                expand(next);
                break;
            }
            return !frontier.isEmpty();
        }

        private void expand(Position position) {
            int x = position.x();
            int y = position.y();
            int z = position.z();
            enqueue(new Position(x + 1, y, z));
            enqueue(new Position(x - 1, y, z));
            enqueue(new Position(x, y + 1, z));
            enqueue(new Position(x, y - 1, z));
            enqueue(new Position(x, y, z + 1));
            enqueue(new Position(x, y, z - 1));
        }

        private void enqueue(Position position) {
            if (position.distance(origin) <= options.distance() && position.loaded(world) && seen.add(position)) {
                frontier.add(position);
            }
        }
    }
}
