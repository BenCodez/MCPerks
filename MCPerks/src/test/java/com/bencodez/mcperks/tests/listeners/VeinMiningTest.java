package com.bencodez.mcperks.tests.listeners;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Deque;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.BlockState;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Item;
import org.bukkit.entity.Player;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockDropItemEvent;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.player.PlayerDropItemEvent;
import org.bukkit.event.player.PlayerChangedWorldEvent;
import org.bukkit.event.player.PlayerItemHeldEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;
import org.bukkit.inventory.meta.Damageable;
import org.bukkit.inventory.meta.ItemMeta;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;
import org.mockito.MockedStatic;

import com.bencodez.mcperks.MCPerksMain;
import com.bencodez.mcperks.listeners.EffectListeners;
import com.bencodez.mcperks.perk.Effect;
import com.bencodez.mcperks.perk.Perk;
import com.bencodez.mcperks.perk.PerkHandler;
import com.bencodez.mcperks.perk.VeinOptions;
import com.bencodez.mcperks.scheduling.OwnerTasks;
import com.bencodez.mcperks.tests.scheduling.BundledOwnerTaskHarness;

class VeinMiningTest {
    private static final Material ORE = Material.DIAMOND_ORE;

    @Test
    void followsSuccessfulFaceConnectedBreaksOnePerTickWithoutReentry() throws Exception {
        try (var fixture = new Fixture()) {
            Block first = fixture.ore(1);
            Block second = fixture.ore(2);
            when(fixture.player.breakBlock(first)).thenAnswer(call -> {
                fixture.listener.onBlockBreak(new BlockBreakEvent(first, fixture.player));
                return true;
            });
            when(fixture.player.breakBlock(second)).thenReturn(true);

            fixture.start();
            verify(fixture.player, never()).breakBlock(any());
            fixture.tick();
            verify(fixture.player).breakBlock(first);
            verify(fixture.player, never()).breakBlock(second);
            fixture.tick();
            verify(fixture.player).breakBlock(second);
            assertTrue(fixture.tasks.isEmpty());
        }
    }

    @Test
    void respectsDistanceEvenWhenMoreBlocksAreAllowed() throws Exception {
        try (var fixture = new Fixture()) {
            when(fixture.perk.getVeinOptions()).thenReturn(new VeinOptions(8, 1, List.of(), List.of()));
            Block near = fixture.ore(1);
            Block far = fixture.ore(2);
            when(fixture.player.breakBlock(near)).thenReturn(true);
            fixture.start();
            while (!fixture.tasks.isEmpty()) fixture.tick();
            verify(fixture.player).breakBlock(near);
            verify(fixture.player, never()).breakBlock(far);
        }
    }

    @Test
    void denialDoesNotTraverseThroughProtectedOre() throws Exception {
        try (var fixture = new Fixture()) {
            Block denied = fixture.ore(1);
            Block beyond = fixture.ore(2);
            fixture.start();
            fixture.tick();
            verify(fixture.player).breakBlock(denied);
            verify(fixture.player, never()).breakBlock(beyond);
            assertTrue(fixture.tasks.isEmpty());
        }
    }

    @Test
    void excludesPlacedOreAndUnloadedChunks() throws Exception {
        try (var fixture = new Fixture()) {
            Block placed = fixture.ore(1);
            when(placed.hasMetadata("Placed")).thenReturn(true);
            Block unloaded = fixture.ore(-1);
            when(fixture.world.isChunkLoaded(-1, 0)).thenReturn(false);
            fixture.start();
            fixture.tick();
            verify(fixture.world, never()).getBlockAt(-1, 64, 0);
            verify(fixture.player, never()).breakBlock(unloaded);
            verify(fixture.player, never()).breakBlock(placed);
        }
    }

    @ParameterizedTest
    @ValueSource(strings = {"cancel", "origin", "expiry", "removed", "disabledWorld", "reload",
            "reconnect", "world", "slot", "tool", "inventoryClick", "drop"})
    void changesBeforeExecutionRetireTheBatch(String change) throws Exception {
        try (var fixture = new Fixture()) {
            fixture.ore(1);
            fixture.start();
            switch (change) {
                case "cancel" -> fixture.event.setCancelled(true);
                case "origin" -> when(fixture.origin.getType()).thenReturn(ORE);
                case "expiry" -> when(fixture.perk.hasUnexpiredActivation(anyLong())).thenReturn(false);
                case "removed" -> fixture.active.clear();
                case "disabledWorld" -> when(fixture.perk.isNotInDisabledWorld("world")).thenReturn(false);
                case "reload" -> {
                    fixture.listener.beginVeinReload();
                    fixture.listener.endVeinReload();
                }
                case "reconnect" -> fixture.listener.onDisconnect(new PlayerQuitEvent(fixture.player, ""));
                case "world" -> fixture.listener.onVeinWorldChange(new PlayerChangedWorldEvent(fixture.player, fixture.world));
                case "slot" -> fixture.listener.onVeinSlotChange(new PlayerItemHeldEvent(fixture.player, 0, 1));
                case "inventoryClick" -> {
                    InventoryClickEvent click = mock(InventoryClickEvent.class);
                    when(click.getWhoClicked()).thenReturn(fixture.player);
                    fixture.listener.onVeinInventoryClick(click);
                }
                case "drop" -> fixture.listener.onVeinItemDrop(new PlayerDropItemEvent(fixture.player, null));
                case "tool" -> when(fixture.inventory.getItemInMainHand()).thenReturn(mock(ItemStack.class));
                default -> fail(change);
            }
            fixture.tick();
            verify(fixture.player, never()).breakBlock(any());
            assertTrue(fixture.tasks.isEmpty());
        }
    }

    @Test
    void refusesAdmissionUntilAllReloadsComplete() throws Exception {
        try (var fixture = new Fixture()) {
            var reloadStarted = CompletableFuture.runAsync(() -> {
                fixture.listener.beginVeinReload();
                fixture.listener.beginVeinReload();
                fixture.listener.endVeinReload();
            });
            reloadStarted.join();
            fixture.admit();
            assertTrue(fixture.tasks.isEmpty());
            CompletableFuture.runAsync(fixture.listener::endVeinReload).join();
            fixture.start();
        }
    }

    @Test
    void asynchronousReloadWaitsForAnAdmittedNativeBreakAndRetiresItsContinuation() throws Exception {
        try (var fixture = new Fixture()) {
            Block first = fixture.ore(1);
            Block second = fixture.ore(2);
            var reload = new CompletableFuture<Void>();
            var entered = new CountDownLatch(1);
            Thread reloadThread = new Thread(() -> {
                entered.countDown();
                fixture.listener.beginVeinReload();
                fixture.listener.endVeinReload();
                reload.complete(null);
            });
            when(fixture.player.breakBlock(first)).thenAnswer(call -> {
                reloadThread.start();
                assertTrue(entered.await(2, TimeUnit.SECONDS));
                assertThrows(TimeoutException.class, () -> reload.get(100, TimeUnit.MILLISECONDS));
                return true;
            });

            fixture.start();
            fixture.tick();
            reload.get(2, TimeUnit.SECONDS);
            while (!fixture.tasks.isEmpty()) fixture.tick();
            verify(fixture.player).breakBlock(first);
            verify(fixture.player, never()).breakBlock(second);
        }
    }

    @Test
    void unrelatedOriginRemovalWithoutMatchingDropEventCannotStartTheVein() throws Exception {
        try (var fixture = new Fixture()) {
            Block neighbor = fixture.ore(1);
            fixture.admit();
            when(fixture.origin.getType()).thenReturn(Material.AIR);
            fixture.confirm(neighbor);
            fixture.tick();
            verify(fixture.player, never()).breakBlock(any());
            assertTrue(fixture.tasks.isEmpty());
        }
    }

    @Test
    void precisionAndPlacedOriginsPreventAdmission() throws Exception {
        try (var fixture = new Fixture()) {
            when(fixture.player.isSneaking()).thenReturn(true);
            when(fixture.plugin.getConfigFile().getPrecisionSuppressedEffects(true))
                    .thenReturn(java.util.Set.of(Effect.VeinMining));
            fixture.admit();
            assertTrue(fixture.tasks.isEmpty());
            when(fixture.player.isSneaking()).thenReturn(false);
            when(fixture.origin.hasMetadata("Placed")).thenReturn(true);
            fixture.admit();
            assertTrue(fixture.tasks.isEmpty());
            when(fixture.origin.hasMetadata("Placed")).thenReturn(false);
            fixture.start();
        }
    }

    @Test
    void wrongTierPickaxeCannotStartTheVein() throws Exception {
        try (var fixture = new Fixture()) {
            ItemStack woodenPickaxe = mock(ItemStack.class);
            when(woodenPickaxe.getType()).thenReturn(Material.WOODEN_PICKAXE);
            when(woodenPickaxe.getAmount()).thenReturn(1);
            when(fixture.inventory.getItemInMainHand()).thenReturn(woodenPickaxe);
            when(fixture.origin.isPreferredTool(woodenPickaxe)).thenReturn(false);
            fixture.admit();
            assertTrue(fixture.tasks.isEmpty());
        }
    }

    @Test
    void emptyOriginDropEventCannotStartTheVein() throws Exception {
        try (var fixture = new Fixture()) {
            fixture.ore(1);
            fixture.admit();
            when(fixture.origin.getType()).thenReturn(Material.AIR);
            fixture.confirm(fixture.origin, List.of());
            fixture.tick();
            verify(fixture.player, never()).breakBlock(any());
            assertTrue(fixture.tasks.isEmpty());
        }
    }

    @Test
    void brokenToolDoesNotAdvanceTheBatch() throws Exception {
        try (var fixture = new Fixture()) {
            Block first = fixture.ore(1);
            fixture.ore(2);
            when(fixture.player.breakBlock(first)).thenAnswer(call -> {
                ItemStack empty = mock(ItemStack.class);
                when(empty.getType()).thenReturn(Material.AIR);
                when(fixture.inventory.getItemInMainHand()).thenReturn(empty);
                return true;
            });
            fixture.start();
            fixture.tick();
            verify(fixture.player).breakBlock(first);
            assertTrue(fixture.tasks.isEmpty());
        }
    }

    @Test
    void malformedOptionsFailClosedAndBoundsAreClamped() throws Exception {
        var config = new YamlConfiguration();
        Method read = VeinOptions.class.getDeclaredMethod("read", FileConfiguration.class);
        read.setAccessible(true);
        VeinOptions defaults = (VeinOptions) read.invoke(null, config);
        assertEquals(8, defaults.blocks());
        assertEquals(4, defaults.distance());
        assertTrue(defaults.allows(ORE, Material.IRON_PICKAXE));
        assertFalse(defaults.allows(ORE, Material.STICK));

        config.set("VeinMining.MaxBlocks", "lots");
        config.set("VeinMining.MaxDistance", Integer.MAX_VALUE);
        config.set("VeinMining.Materials", "DIAMOND_ORE");
        VeinOptions invalid = (VeinOptions) read.invoke(null, config);
        assertEquals(1, invalid.blocks());
        assertEquals(8, invalid.distance());
        assertFalse(invalid.allows(ORE, Material.IRON_PICKAXE));
        config.set("VeinMining", false);
        assertEquals(1, ((VeinOptions) read.invoke(null, config)).blocks());
    }

    @Test
    void requiresOptInAndRespectsBlockLists() throws Exception {
        try (var fixture = new Fixture()) {
            when(fixture.perk.hasEffect(Effect.VeinMining)).thenReturn(false);
            fixture.admit();
            assertTrue(fixture.tasks.isEmpty());
            when(fixture.perk.hasEffect(Effect.VeinMining)).thenReturn(true);
            fixture.perk.getBlacklistedBlocks().add(ORE);
            fixture.admit();
            assertTrue(fixture.tasks.isEmpty());
        }
    }

    @Test
    void listenerStartupAdmitsVeinThroughRealOwnerScheduler() throws Exception {
        try (var fixture = new Fixture(false); var bukkit = mockStatic(Bukkit.class)) {
            when(fixture.plugin.isEnabled()).thenReturn(true);
            when(fixture.player.isValid()).thenReturn(true);
            var harness = new BundledOwnerTaskHarness(fixture.plugin, false, false);
            bukkit.when(Bukkit::getPluginManager).thenReturn(harness.lifecycle.manager);
            doCallRealMethod().when(fixture.plugin).loadListeners();
            fixture.plugin.loadListeners();
            try {
                var registered = ArgumentCaptor.forClass(EffectListeners.class);
                verify(harness.lifecycle.manager).registerEvents(registered.capture(), eq(fixture.plugin));
                fixture.listener = registered.getValue();
                Block first = fixture.ore(1);
                when(fixture.player.breakBlock(first)).thenReturn(true);

                fixture.admit();
                when(fixture.origin.getType()).thenReturn(Material.AIR);
                fixture.confirm(fixture.origin);
                assertEquals(1, harness.timers.size());
                harness.timers.remove().run();
                verify(fixture.player).breakBlock(first);
            } finally {
                OwnerTasks.shutdown(fixture.plugin);
            }
        }
    }

    @ParameterizedTest
    @CsvSource({"100,95,true", "100,101,true", "100,102,false"})
    void repairKeepsTheVeinGoingButUnexpectedWearStopsIt(int before, int after, boolean continues) throws Exception {
        try (var fixture = new Fixture()) {
            Block first = fixture.ore(1);
            Block second = fixture.ore(2);
            fixture.wear(before);
            when(fixture.player.breakBlock(first)).thenAnswer(call -> {
                fixture.wear(after);
                return true;
            });
            when(fixture.player.breakBlock(second)).thenReturn(true);
            fixture.start();
            while (!fixture.tasks.isEmpty()) fixture.tick();
            verify(fixture.player, times(continues ? 1 : 0)).breakBlock(second);
        }
    }

    @Test
    void repairBetweenBreaksDoesNotStopTheVein() throws Exception {
        try (var fixture = new Fixture()) {
            Block first = fixture.ore(1);
            fixture.wear(100);
            when(fixture.player.breakBlock(first)).thenReturn(true);
            fixture.start();
            fixture.wear(82);
            fixture.tick();
            verify(fixture.player).breakBlock(first);
        }
    }

    /** Item metadata that compares by its remaining damage, as the server's implementation does. */
    private static ItemMeta meta(int damage) {
        int[] value = { damage };
        return (ItemMeta) Proxy.newProxyInstance(VeinMiningTest.class.getClassLoader(),
                new Class<?>[] { ItemMeta.class, Damageable.class }, (proxy, method, args) -> switch (method.getName()) {
                case "getDamage" -> value[0];
                case "setDamage" -> { value[0] = (int) args[0]; yield null; }
                case "equals" -> args[0] instanceof Damageable other && other.getDamage() == value[0];
                case "hashCode" -> value[0];
                default -> throw new UnsupportedOperationException(method.getName());
                });
    }

    private static final class Fixture implements AutoCloseable {
        final MCPerksMain plugin = mock(MCPerksMain.class, RETURNS_DEEP_STUBS);
        final Player player = mock(Player.class);
        final PlayerInventory inventory = mock(PlayerInventory.class);
        final World world = mock(World.class);
        final Perk perk = mock(Perk.class, RETURNS_DEEP_STUBS);
        final CopyOnWriteArrayList<Perk> active = new CopyOnWriteArrayList<>();
        final Deque<Runnable> tasks = new ArrayDeque<>();
        EffectListeners listener = new EffectListeners(plugin);
        final Block origin = ore(0);
        final BlockBreakEvent event = new BlockBreakEvent(origin, player);
        final MockedStatic<OwnerTasks> scheduler;

        Fixture() {
            this(true);
        }

        Fixture(boolean stubScheduler) {
            UUID id = UUID.randomUUID();
            when(player.getUniqueId()).thenReturn(id);
            when(player.getWorld()).thenReturn(world);
            when(player.getLocation()).thenReturn(new Location(world, 0, 64, 0));
            when(player.getGameMode()).thenReturn(GameMode.SURVIVAL);
            when(player.isOnline()).thenReturn(true);
            when(player.getInventory()).thenReturn(inventory);
            when(world.getName()).thenReturn("world");
            when(world.getMaxHeight()).thenReturn(256);
            when(world.isChunkLoaded(anyInt(), anyInt())).thenReturn(true);
            Block empty = mock(Block.class);
            when(empty.getType()).thenReturn(Material.AIR);
            when(world.getBlockAt(anyInt(), anyInt(), anyInt())).thenReturn(empty);
            when(world.getBlockAt(0, 64, 0)).thenReturn(origin);

            ItemStack tool = mock(ItemStack.class);
            when(tool.getType()).thenReturn(Material.IRON_PICKAXE);
            when(tool.getAmount()).thenReturn(1);
            when(tool.clone()).thenReturn(tool);
            when(inventory.getItemInMainHand()).thenReturn(tool);

            PerkHandler handler = mock(PerkHandler.class);
            when(plugin.getPerkHandler()).thenReturn(handler);
            active.add(perk);
            when(handler.getActivePerks()).thenReturn(active);
            when(handler.effectActive(Effect.VeinMining, id.toString(), "world")).thenReturn(true);
            when(handler.getPerk("miner")).thenReturn(perk);
            when(perk.getPerk()).thenReturn("miner");
            when(perk.hasEffect(Effect.VeinMining)).thenReturn(true);
            when(perk.isNotInDisabledWorld("world")).thenReturn(true);
            when(perk.getEffectedPlayers()).thenReturn(new ArrayList<>(List.of(id.toString())));
            when(perk.hasUnexpiredActivation(anyLong())).thenReturn(true);
            when(perk.getVeinOptions()).thenReturn(new VeinOptions(3, 4, List.of(), List.of()));
            when(perk.getBlacklistedBlocks()).thenReturn(new ArrayList<>());
            when(perk.getWhitelistedBlocks()).thenReturn(new ArrayList<>());
            when(perk.getWhitelistedTools()).thenReturn(new ArrayList<>());
            when(perk.getRequiredEnchants()).thenReturn(new HashMap<>());
            scheduler = stubScheduler ? mockStatic(OwnerTasks.class) : null;
            if (scheduler != null) {
                scheduler.when(() -> OwnerTasks.later(eq(plugin), eq(player), any(), any(), eq(1L)))
                        .thenAnswer(call -> { tasks.add(call.getArgument(2)); return null; });
            }
        }

        Block ore(int x) {
            Block block = mock(Block.class);
            when(block.getType()).thenReturn(ORE);
            when(block.isPreferredTool(any())).thenReturn(true);
            when(block.getWorld()).thenReturn(world);
            when(block.getX()).thenReturn(x);
            when(block.getY()).thenReturn(64);
            when(block.getLocation()).thenReturn(new Location(world, x, 64, 0));
            when(world.getBlockAt(x, 64, 0)).thenReturn(block);
            return block;
        }

        void wear(int damage) {
            ItemStack tool = mock(ItemStack.class);
            when(tool.getType()).thenReturn(Material.IRON_PICKAXE);
            when(tool.getAmount()).thenReturn(1);
            when(tool.clone()).thenReturn(tool);
            when(tool.getItemMeta()).thenAnswer(call -> meta(damage));
            when(inventory.getItemInMainHand()).thenReturn(tool);
        }

        void admit() throws Exception {
            Method admit = EffectListeners.class.getDeclaredMethod("admitVein", BlockBreakEvent.class);
            admit.setAccessible(true);
            admit.invoke(listener, event);
        }

        void start() throws Exception {
            admit();
            assertEquals(1, tasks.size());
            when(origin.getType()).thenReturn(Material.AIR);
            confirm(origin);
        }

        void confirm(Block block) {
            confirm(block, List.of(mock(Item.class)));
        }

        void confirm(Block block, List<Item> drops) {
            BlockState before = mock(BlockState.class);
            when(before.getType()).thenReturn(ORE);
            listener.onVeinOriginDrop(new BlockDropItemEvent(block, before, player, drops));
        }

        void tick() {
            tasks.remove().run();
        }

        @Override
        public void close() {
            if (scheduler != null) scheduler.close();
        }
    }
}
