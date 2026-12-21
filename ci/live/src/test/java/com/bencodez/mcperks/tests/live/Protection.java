package com.bencodez.mcperks.tests.live;

import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.block.BlockState;
import org.bukkit.block.data.Ageable;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;
import org.bukkit.plugin.PluginManager;

final class Protection implements Listener {
    private final LiveProbe probe;
    private final Player player;
    private int seedsDuringReplant = -1;

    @EventHandler(priority = EventPriority.MONITOR)
    public void replant(BlockPlaceEvent event) {
        if (event.getBlock().equals(at(1, 2)) && event.getBlock().getType() == Material.WHEAT) {
            seedsDuringReplant = player.getInventory().getItem(9).getAmount();
        }
    }

    private Block lastClick;
    private final java.util.Iterator<Material> hoes = java.util.Arrays.stream(Material.values())
            .filter(material -> !material.isLegacy() && material.name().endsWith("_HOE")).iterator();

    @EventHandler(priority = EventPriority.MONITOR)
    public void clicked(PlayerInteractEvent event) {
        if (event.getPlayer() == player && event.getHand() == EquipmentSlot.HAND
                && event.getAction() == org.bukkit.event.block.Action.RIGHT_CLICK_BLOCK) {
            lastClick = event.getClickedBlock();
        }
        probe.getLogger().info("Interaction " + event.getAction() + " block=" + event.useInteractedBlock()
                + " item=" + event.useItemInHand());
    }

    private boolean deniedOre;
    private boolean lateCancel;

    Protection(LiveProbe probe) {
        this.probe = probe;
        player = probe.player;
    }

    private Block at(int x, int z) {
        return player.getWorld().getBlockAt(x, 65, z);
    }

    void start() {
        PluginManager pm = Bukkit.getPluginManager();
        probe.check(pm.isPluginEnabled("WorldGuard") && pm.isPluginEnabled("WorldEdit"), "missing protection");
        pm.registerEvents(this, probe);
        for (int x = -1; x <= 5; x++) {
            for (int z = -2; z <= 3; z++) {
                at(x, z).getRelative(BlockFace.DOWN).setType(Material.STONE);
            }
        }
        probe.check(player.teleport(new Location(player.getWorld(), 0.5, 65, 0.5)), "arena teleport failed");
        player.getInventory().clear();
        player.getInventory().setItemInMainHand(new ItemStack(Material.DIAMOND_PICKAXE));
        for (int x = 1; x <= 5; x++) at(x, 0).setType(Material.DIAMOND_ORE);
        for (String perk : new String[]{"VeinMining", "RightClickHarvest", "AutoBlockRefill"}) {
            probe.activate(perk, 90);
        }
        probe.later(12, () -> {
            probe.check(player.getLocation().distanceSquared(new Location(player.getWorld(), 0.5, 65, 0.5)) < 1,
                    "arena teleport not acknowledged: " + player.getLocation());
            // Use the server's survival break path with the connected non-op and its real tool.
            probe.check(player.breakBlock(at(1, 0)), "native origin break denied");
            probe.later(15, this::verifyMining);
        });
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void observe(BlockBreakEvent event) {
        if (event.getBlock().equals(at(3, 0)) && event.isCancelled()) deniedOre = true;
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void cancel(BlockBreakEvent event) {
        if (event.getBlock().equals(at(1, 1))) {
            event.setCancelled(true);
            lateCancel = true;
        }
    }

    private void verifyMining() {
        probe.check(at(1, 0).isEmpty(), "player did not mine the origin");
        probe.check(at(2, 0).isEmpty(), "allowed adjacent ore not mined");
        probe.check(deniedOre, "WorldGuard did not cancel secondary break");
        for (int x = 3; x <= 5; x++) {
            probe.check(at(x, 0).getType() == Material.DIAMOND_ORE, "protected boundary crossed");
        }
        for (int x = 1; x <= 2; x++) at(x, 1).setType(Material.IRON_ORE);
        player.breakBlock(at(1, 1));
        probe.later(6, () -> {
            probe.check(lateCancel && at(1, 1).getType() == Material.IRON_ORE
                    && at(2, 1).getType() == Material.IRON_ORE, "cancelled break started a vein");
            player.setSneaking(true);
            at(1, -2).setType(Material.GOLD_ORE);
            at(2, -2).setType(Material.GOLD_ORE);
            probe.check(player.breakBlock(at(1, -2)), "precision origin denied");
            probe.later(6, this::precision);
        });
    }

    private void precision() {
        probe.check(at(2, -2).getType() == Material.GOLD_ORE, "precision did not suppress chaining");
        player.setSneaking(false);
        // Player placement metadata must prevent chaining, unlike the unmarked
        // ore just mined with Player.breakBlock.
        Block placed = at(1, -1);
        BlockState previous = placed.getState();
        placed.setType(Material.COAL_ORE);
        at(2, -1).setType(Material.COAL_ORE);
        BlockPlaceEvent placement = new BlockPlaceEvent(placed, previous, placed.getRelative(BlockFace.DOWN),
                new ItemStack(Material.COAL_ORE), player, true, EquipmentSlot.HAND);
        Bukkit.getPluginManager().callEvent(placement);
        probe.check(!placement.isCancelled() && placed.hasMetadata("Placed"), "placement not recorded");
        probe.check(player.breakBlock(placed), "placed origin break denied");
        probe.later(6, () -> {
            probe.check(at(2, -1).getType() == Material.COAL_ORE, "placed origin started a vein");
            probe.getLogger().info("VEIN_PASSED native break, region boundary, precision and placed ore");
            bonuses();
        });
    }

    private void bonuses() {
        probe.activate("AutoItemPickups", 90);
        probe.activate("Farmer", 90);
        probe.activate("Fortune", 90);
        probe.later(5, () -> {
            player.getInventory().clear();
            player.getInventory().setItemInMainHand(new ItemStack(Material.IRON_HOE));
            player.getInventory().setItem(9, new ItemStack(Material.WHEAT_SEEDS, 4));
            harvest(3, true);
        });
    }

    private void harvest(int x, boolean denied) {
        lastClick = null;
        seedsDuringReplant = -1;
        Block crop = at(x, 2);
        crop.getRelative(BlockFace.DOWN).setType(Material.FARMLAND);
        Ageable wheat = (Ageable) Material.WHEAT.createBlockData();
        wheat.setAge(wheat.getMaximumAge());
        crop.setBlockData(wheat);
        PlayerInventory inv = player.getInventory();
        probe.getLogger().info(denied ? "PROBE_ACTION protected" : "PROBE_ACTION harvest");
        probe.later(9, () -> {
            probe.check(crop.equals(lastClick), "server did not receive crop click at x=" + x);
            probe.check(crop.getBlockData() instanceof Ageable data
                    && (denied ? data.getAge() == data.getMaximumAge() : data.getAge() < data.getMaximumAge()),
                    "incorrect crop state, denied=" + denied);
            // AutoPickup can refill the seed slot after the synthetic validation.
            probe.check(denied ? inv.getItem(9).getAmount() == 4 : seedsDuringReplant == 3,
                    "incorrect seed consumption");
            if (denied) {
                probe.check(!inv.contains(Material.WHEAT), "protected crop gave drops");
                noHarvest(Material.IRON_HOE, 0, () -> noHarvest(Material.STICK, 4, this::nextHoe));
            } else {
                probe.check(inv.contains(Material.WHEAT), "AutoPickup did not collect the base drop");
                int wheatCount = inv.all(Material.WHEAT).values().stream().mapToInt(ItemStack::getAmount).sum();
                for (Entity entity : crop.getWorld().getNearbyEntities(crop.getLocation(), 3, 3, 3)) {
                    if (!(entity instanceof org.bukkit.entity.Item item)) continue;
                    Material type = item.getItemStack().getType();
                    if (type == Material.WHEAT) wheatCount += item.getItemStack().getAmount();
                    // Isolate repeated clicks before Farmer drops can merge with the next harvest.
                    if (type == Material.WHEAT || type == Material.WHEAT_SEEDS) item.remove();
                }
                probe.check(wheatCount == 2, "expected one wheat and one Farmer bonus, got " + wheatCount);
                nextHoe();
            }
        });
    }

    private void noHarvest(Material tool, int seeds, Runnable next) {
        PlayerInventory inv = player.getInventory();
        inv.clear();
        inv.setItemInMainHand(new ItemStack(tool));
        if (seeds > 0) inv.setItem(9, new ItemStack(Material.WHEAT_SEEDS, seeds));
        Block crop = at(1, 2);
        crop.getRelative(BlockFace.DOWN).setType(Material.FARMLAND);
        Ageable wheat = (Ageable) Material.WHEAT.createBlockData();
        wheat.setAge(wheat.getMaximumAge());
        crop.setBlockData(wheat);
        lastClick = null;
        probe.getLogger().info("PROBE_ACTION harvest");
        probe.later(9, () -> {
            probe.check(crop.equals(lastClick) && wheat.equals(crop.getBlockData()), "invalid harvest: " + tool);
            probe.check(!inv.contains(Material.WHEAT) && (seeds == 0 ? inv.getItem(9) == null
                    : inv.getItem(9).getAmount() == seeds), "invalid harvest changed inventory");
            next.run();
        });
    }

    private void nextHoe() {
        if (!hoes.hasNext()) {
            place(3, EquipmentSlot.HAND, true);
            return;
        }
        Material hoe = hoes.next();
        probe.getLogger().info("Harvest test: " + hoe);
        PlayerInventory inv = player.getInventory();
        inv.clear();
        inv.setItemInMainHand(new ItemStack(hoe));
        inv.setItem(9, new ItemStack(Material.WHEAT_SEEDS, 4));
        harvest(1, false);
    }

    // Drive Bukkit's actual listeners. Simulate vanilla consumption only after approval.
    private void place(int x, EquipmentSlot hand, boolean denied) {
        PlayerInventory inv = player.getInventory();
        inv.clear();
        inv.setItem(hand, new ItemStack(Material.STONE));
        inv.setItem(9, new ItemStack(Material.STONE, 12));
        Block block = at(x, -1);
        BlockState replaced = block.getState();
        block.setType(Material.STONE);
        BlockPlaceEvent event = new BlockPlaceEvent(block, replaced, block.getRelative(BlockFace.DOWN),
                inv.getItem(hand), player, true, hand);
        Bukkit.getPluginManager().callEvent(event);
        probe.check((event.isCancelled() || !event.canBuild()) == denied, "wrong WorldGuard placement result");
        if (denied) replaced.update(true);
        else inv.setItem(hand, new ItemStack(Material.AIR));
        probe.later(4, () -> {
            probe.check(inv.getItem(hand).getAmount() == (denied ? 1 : 12), "wrong refill for " + hand);
            probe.check(denied ? inv.getItem(9).getAmount() == 12 : inv.getItem(9) == null, "storage changed");
            if (denied && hand == EquipmentSlot.HAND) place(3, EquipmentSlot.OFF_HAND, true);
            else if (denied) place(1, EquipmentSlot.HAND, false);
            else if (hand == EquipmentSlot.HAND) place(2, EquipmentSlot.OFF_HAND, false);
            else tree();
        });
    }

    private void tree() {
        player.getInventory().clear();
        player.getInventory().setItemInMainHand(new ItemStack(Material.DIAMOND_AXE));
        probe.activate("TreeHarvest", 90);
        for (int x = 1; x <= 3; x++) at(x, 3).setType(Material.OAK_LOG);
        probe.later(5, () -> {
            player.breakBlock(at(1, 3));
            probe.check(at(2, 3).isEmpty(), "permitted log remained");
            probe.check(at(3, 3).getType() == Material.OAK_LOG, "protected log harvested");
            player.getInventory().clear();
            player.getInventory().setItemInMainHand(new ItemStack(Material.DIAMOND_PICKAXE));
            probe.activate("IncreaseMiningArea", 90);
            for (int x = 1; x <= 3; x++) at(x, 3).setType(Material.STONE);
            probe.later(5, () -> {
                player.breakBlock(at(2, 3));
                probe.check(at(1, 3).isEmpty(), "permitted area not mined");
                probe.check(at(3, 3).getType() == Material.STONE, "protected stone mined");
                probe.check(probe.plugin.getEffectHandler().getBlockBreakEvents().isEmpty(),
                        "cancelled validation event leaked");
                probe.pass();
            });
        });
    }
}
