package com.bencodez.mcperks.tests.listeners;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.UUID;
import java.util.Set;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicReference;

import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.block.BlockState;
import org.bukkit.block.data.Ageable;
import org.bukkit.entity.Item;
import org.bukkit.entity.Player;
import org.bukkit.event.Event;
import org.bukkit.event.block.Action;
import org.bukkit.event.block.BlockCanBuildEvent;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockDropItemEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.player.PlayerChangedWorldEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.FurnaceRecipe;
import org.bukkit.inventory.Recipe;
import org.bukkit.inventory.RecipeChoice;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;
import org.bukkit.metadata.MetadataValue;
import org.bukkit.plugin.Plugin;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

import com.bencodez.mcperks.MCPerksMain;
import com.bencodez.mcperks.listeners.EffectListeners;
import com.bencodez.mcperks.listeners.RightClickHarvest;
import com.bencodez.mcperks.perk.Effect;
import com.bencodez.mcperks.perk.Perk;
import com.bencodez.mcperks.perk.PerkHandler;
import com.bencodez.mcperks.scheduling.OwnerTasks;
import com.bencodez.mcperks.tests.scheduling.OwnerTaskHarness;

/** Exercises the real listener and owner admission with controlled Bukkit event outcomes. */
class RightClickHarvestTest {
    private final MCPerksMain plugin = mock(MCPerksMain.class);
    private final Player player = mock(Player.class);
    private final World world = mock(World.class);
    private final Block block = mock(Block.class);
    private final BlockState empty = mock(BlockState.class);
    private final Ageable crop = mock(Ageable.class);
    private final Ageable sprout = mock(Ageable.class);
    private final PlayerInventory inventory = mock(PlayerInventory.class);
    private final Perk perk = mock(Perk.class);
    private final AtomicReference<Perk> definition = new AtomicReference<>(perk);
    private final UUID uuid = UUID.randomUUID();
    private final ItemStack tool = stack(Material.IRON_HOE, 1);
    private final AtomicReference<ItemStack> seed = new AtomicReference<>();
    private final CopyOnWriteArrayList<Perk> active = new CopyOnWriteArrayList<>();
    private OwnerTaskHarness scheduler;
    private RightClickHarvest listener;

    @BeforeEach void setup() {
        when(plugin.isEnabled()).thenReturn(true);
        scheduler = new OwnerTaskHarness(plugin, player);
        listener = new RightClickHarvest(plugin);
        when(plugin.getServer().getPlayer(uuid)).thenReturn(player);
        when(player.getUniqueId()).thenReturn(uuid);
        when(player.isOnline()).thenReturn(true);
        when(player.getGameMode()).thenReturn(GameMode.SURVIVAL);
        when(player.getWorld()).thenReturn(world);
        when(player.getEyeLocation()).thenReturn(new Location(world, 4, 65, 4));
        when(player.getInventory()).thenReturn(inventory);
        when(world.getName()).thenReturn("farm");
        when(world.isChunkLoaded(0, 0)).thenReturn(true);
        when(block.getWorld()).thenReturn(world);
        when(block.getLocation()).thenAnswer(call -> new Location(world, 4, 64, 4));
        when(block.getBlockData()).thenReturn(crop);
        when(block.getRelative(BlockFace.DOWN)).thenReturn(mock(Block.class));
        when(block.getState()).thenReturn(empty);
        when(empty.update(true, false)).thenReturn(true);
        when(block.canPlace(sprout)).thenReturn(true);
        when(crop.clone()).thenReturn(sprout);
        when(inventory.getItemInMainHand()).thenReturn(tool);
        when(inventory.getStorageContents()).thenAnswer(call -> new ItemStack[] {tool, seed.get()});
        when(inventory.getItem(1)).thenAnswer(call -> seed.get());
        doAnswer(call -> {
            seed.set(call.getArgument(1));
            return null;
        }).when(inventory).setItem(eq(1), nullable(ItemStack.class));
        doAnswer(call -> {
            when(block.getBlockData()).thenReturn(sprout);
            return null;
        }).when(block).setBlockData(sprout, false);
        when(player.breakBlock(block)).thenAnswer(call -> {
            when(block.isEmpty()).thenReturn(true);
            return true;
        });
        when(perk.isActiveAt(anyLong())).thenReturn(true);
        when(perk.isEnabled()).thenReturn(true);
        when(perk.getPerk()).thenReturn("harvest");
        when(perk.hasEffect(Effect.RightClickHarvest)).thenReturn(true);
        when(perk.getEffectedPlayers()).thenReturn(new ArrayList<>(List.of(uuid.toString())));
        when(perk.isNotInDisabledWorld("farm")).thenReturn(true);
        PerkHandler perks = mock(PerkHandler.class);
        active.add(perk);
        when(plugin.getPerkHandler()).thenReturn(perks);
        when(perks.getActivePerks()).thenReturn(active);
        when(perks.getPerk("harvest")).thenAnswer(call -> definition.get());
        crop(Material.WHEAT, Material.WHEAT_SEEDS, 7);
    }

    @AfterEach void close() {
        OwnerTasks.shutdown(plugin);
    }

    @ParameterizedTest
    @CsvSource({"[],AIR,true", "[],STICK,true", "[HOES],AIR,false", "[HOES],STICK,false",
            "[HOES],DIAMOND_HOE,true", "'[HOES, AIR]',AIR,true", "'[HOES, AIR]',STICK,false",
            "'[HOES, AIR]',WOODEN_HOE,true", "[IRON_HOE],DIAMOND_HOE,false"})
    void toolOptionsApplyToActualHarvest(String tools, Material held, boolean allowed) throws Exception {
        var config = new org.bukkit.configuration.file.YamlConfiguration();
        config.loadFromString("WhitelistedTools: " + tools);
        var loader = mock(com.bencodez.mcperks.configs.ConfigPerks.class);
        when(loader.getData("Crop")).thenReturn(config);
        when(loader.getPerkWhiteListedTools("Crop")).thenCallRealMethod();
        var whitelist = loader.getPerkWhiteListedTools("Crop");
        when(perk.getWhitelistedTools()).thenReturn(whitelist);
        when(tool.getType()).thenReturn(held);
        when(tool.getAmount()).thenReturn(held == Material.AIR ? 0 : 1);
        listener.onInteract(click());
        if (allowed) {
            runPending();
            verify(player).breakBlock(block);
            verify(block).setBlockData(sprout, false);
            assertNull(seed.get());
        } else {
            assertTrue(scheduler.timers.isEmpty());
            verify(player, never()).breakBlock(block);
            assertNotNull(seed.get());
        }
    }

    @ParameterizedTest
    @CsvSource({"WHEAT,WHEAT_SEEDS,7", "CARROTS,CARROT,7", "POTATOES,POTATO,7",
            "BEETROOTS,BEETROOT_SEEDS,3", "NETHER_WART,NETHER_WART,3"})
    void matureCropBreaksOnceAndUsesOneSeed(Material cropType, Material seedType, int maxAge) {
        crop(cropType, seedType, maxAge);
        listener.onInteract(click());
        listener.onInteract(click());

        runPending();

        assertTrue(scheduler.timers.isEmpty());
        assertNull(seed.get());
        verify(player).breakBlock(block);
        verify(sprout).setAge(0);
        verify(block).setBlockData(sprout, false);
        verify(scheduler.lifecycle.manager).callEvent(any(BlockCanBuildEvent.class));
        verify(scheduler.lifecycle.manager).callEvent(any(BlockPlaceEvent.class));
        verify(empty, never()).update(anyBoolean(), anyBoolean());
    }

    @ParameterizedTest
    @ValueSource(strings = {"interaction", "item", "break", "canBuild", "place", "placeBuild"})
    void deniedActionsKeepSeed(String denial) {
        PlayerInteractEvent event = click();
        if ("interaction".equals(denial)) {
            when(event.useInteractedBlock()).thenReturn(Event.Result.DENY);
        } else if ("break".equals(denial)) {
            when(player.breakBlock(block)).thenReturn(false);
        } else {
            doAnswer(call -> {
                Event protection = call.getArgument(0);
                if (protection instanceof BlockCanBuildEvent build && "canBuild".equals(denial)) {
                    build.setBuildable(false);
                } else if (protection instanceof BlockPlaceEvent place) {
                    if ("place".equals(denial)) place.setCancelled(true);
                    if ("placeBuild".equals(denial)) place.setBuild(false);
                }
                return null;
            }).when(scheduler.lifecycle.manager).callEvent(any());
        }

        listener.onInteract(event);
        if ("item".equals(denial)) when(event.useItemInHand()).thenReturn(Event.Result.DENY);
        Runnable scheduled = scheduler.timers.poll();
        if (scheduled != null) scheduled.run();

        assertNotNull(seed.get());
        if (denial.startsWith("place")) {
            verify(empty).update(true, false);
            verify(inventory).setItem(1, null);
            verify(inventory).setItem(1, seed.get());
        } else {
            verify(inventory, never()).setItem(anyInt(), nullable(ItemStack.class));
            verify(block, never()).setBlockData(any(), anyBoolean());
        }
        if (denial.equals("interaction") || denial.equals("item")) verify(player, never()).breakBlock(block);
        else verify(player).breakBlock(block);
    }

    @ParameterizedTest
    @ValueSource(strings = {"expired", "removed", "reload", "quit", "world", "distance", "crop", "slot", "tool", "seed"})
    void rejectsStaleRequests(String change) {
        listener.onInteract(click());
        switch (change) {
            case "expired" -> when(perk.isActiveAt(anyLong())).thenReturn(false);
            case "removed" -> active.clear();
            case "reload" -> listener.invalidate();
            case "quit" -> {
                PlayerQuitEvent quit = mock(PlayerQuitEvent.class);
                when(quit.getPlayer()).thenReturn(player);
                listener.onQuit(quit);
            }
            case "world" -> listener.onWorldChange(new PlayerChangedWorldEvent(player, world));
            case "distance" -> when(player.getEyeLocation()).thenReturn(new Location(world, 20, 64, 4));
            case "crop" -> when(block.getBlockData()).thenReturn(mock(Ageable.class));
            case "slot" -> when(inventory.getHeldItemSlot()).thenReturn(1);
            case "tool" -> {
                ItemStack newTool = stack(Material.DIAMOND_HOE, 1);
                when(inventory.getItemInMainHand()).thenReturn(newTool);
            }
            case "seed" -> seed.set(null);
            default -> fail(change);
        }

        runPending();

        verify(player, never()).breakBlock(block);
        verify(inventory, never()).setItem(anyInt(), nullable(ItemStack.class));
    }

    @ParameterizedTest
    @ValueSource(strings = {"optIn", "disabledWorld", "immature", "noSeed", "customSeed", "tool", "block", "enchant", "offhand"})
    void rejectsIneligibleClicks(String restriction) {
        PlayerInteractEvent event = click();
        switch (restriction) {
            case "optIn" -> when(perk.hasEffect(Effect.RightClickHarvest)).thenReturn(false);
            case "disabledWorld" -> when(perk.isNotInDisabledWorld("farm")).thenReturn(false);
            case "immature" -> when(crop.getAge()).thenReturn(6);
            case "noSeed" -> seed.set(null);
            case "customSeed" -> when(seed.get().hasItemMeta()).thenReturn(true);
            case "tool" -> when(perk.getWhitelistedTools()).thenReturn(new ArrayList<>(List.of(Material.DIAMOND_HOE)));
            case "block" -> when(perk.getBlacklistedBlocks()).thenReturn(new ArrayList<>(List.of(Material.WHEAT)));
            case "enchant" -> when(perk.getRequiredEnchants()).thenReturn(new HashMap<>(java.util.Map.of("invalid key", 1)));
            case "offhand" -> when(event.getHand()).thenReturn(EquipmentSlot.OFF_HAND);
            default -> fail(restriction);
        }

        listener.onInteract(event);

        assertTrue(scheduler.timers.isEmpty());
        verify(player, never()).breakBlock(block);
    }

    @Test void protectionCallbackCannotReenterHarvestOrSpendReplacementSeed() {
        doAnswer(call -> {
            if (call.getArgument(0) instanceof BlockPlaceEvent place) {
                listener.onInteract(click());
                place.setCancelled(true);
                seed.set(stack(Material.WHEAT_SEEDS, 5));
            }
            return null;
        }).when(scheduler.lifecycle.manager).callEvent(any());

        listener.onInteract(click());
        runPending();

        assertTrue(scheduler.timers.isEmpty());
        verify(player).breakBlock(block);
        verify(empty).update(true, false);
        verify(inventory).setItem(1, null);
        verify(inventory).addItem(any(ItemStack.class));
        assertEquals(5, seed.get().getAmount());
    }

    @Test void disconnectDuringPlacementReturnsSeedToWorldInsteadOfOldInventory() {
        doAnswer(call -> {
            if (call.getArgument(0) instanceof BlockPlaceEvent) {
                when(player.isOnline()).thenReturn(false);
            }
            return null;
        }).when(scheduler.lifecycle.manager).callEvent(any());

        listener.onInteract(click());
        runPending();

        verify(empty).update(true, false);
        assertNull(seed.get());
        verify(world).dropItemNaturally(any(Location.class), any(ItemStack.class));
    }

    @ParameterizedTest
    @ValueSource(strings = {"WHEAT", "CARROTS"})
    void deniedPlacementPreservesObservableReplacement(Material replacement) {
        Ageable changed = mock(Ageable.class);
        when(changed.getMaterial()).thenReturn(replacement);
        when(changed.getAge()).thenReturn(1);
        doAnswer(call -> {
            if (call.getArgument(0) instanceof BlockPlaceEvent place) {
                when(block.getBlockData()).thenReturn(changed);
                place.setCancelled(true);
            }
            return null;
        }).when(scheduler.lifecycle.manager).callEvent(any());

        listener.onInteract(click());
        runPending();

        verify(empty, never()).update(true, false);
        assertNull(seed.get());
        assertSame(changed, block.getBlockData());
    }

    @Test void placementEventReportsOneSeedFromTheStack() {
        ItemStack original = stack(Material.WHEAT_SEEDS, 3);
        ItemStack remainder = stack(Material.WHEAT_SEEDS, 3);
        ItemStack placed = stack(Material.WHEAT_SEEDS, 3);
        when(original.clone()).thenReturn(original, remainder, placed);
        seed.set(original);
        doAnswer(call -> {
            if (call.getArgument(0) instanceof BlockPlaceEvent event) {
                assertEquals(1, event.getItemInHand().getAmount());
            }
            return null;
        }).when(scheduler.lifecycle.manager).callEvent(any());

        listener.onInteract(click());
        runPending();

        assertEquals(2, seed.get().getAmount());
    }

    @Test void callbackRemovingTentativeCropCannotKeepTheSeed() {
        doAnswer(call -> {
            if (call.getArgument(0) instanceof BlockPlaceEvent place) {
                BlockBreakEvent nested = new BlockBreakEvent(block, player);
                listener.guardBreak(nested);
                assertTrue(nested.isCancelled());
                assertNull(seed.get());
                // A direct world mutation does not dispatch a player break event.
                when(block.getBlockData()).thenReturn(mock(Ageable.class));
                place.setCancelled(true);
            }
            return null;
        }).when(scheduler.lifecycle.manager).callEvent(any());

        listener.onInteract(click());
        runPending();

        assertNull(seed.get());
        verify(empty, never()).update(anyBoolean(), anyBoolean());
    }

    @ParameterizedTest
    @ValueSource(strings = {"allowed", "cancelled", "invalidated", "fortune", "nested", "earlierNested", "duplicateDrops", "finalNoDrops", "bonusExpired", "empty", "filtered", "spawnDenied"})
    void farmerBonusFollowsNativeDropDecisionAndAutoPlantDoesNotRun(String outcome) {
        Effect bonusEffect = "fortune".equals(outcome) ? Effect.Fortune : Effect.Farmer;
        when(perk.hasEffect(bonusEffect)).thenReturn(true);
        when(perk.getIncreasePercent(bonusEffect)).thenReturn(100.0);
        when(perk.getBlocks()).thenReturn(new ArrayList<>(List.of(Material.WHEAT)));
        when(block.getType()).thenReturn(Material.WHEAT);
        ItemStack bonus = stack(Material.WHEAT, 1);
        ItemStack removedBonus = stack(Material.WHEAT_SEEDS, 1);
        Item nativeDrop = mock(Item.class);
        Item filteredDrop = mock(Item.class);
        when(nativeDrop.getItemStack()).thenReturn(bonus);
        when(nativeDrop.isValid()).thenReturn(true);
        when(filteredDrop.getItemStack()).thenReturn(removedBonus);
        when(filteredDrop.isValid()).thenReturn(true);
        EffectListeners effects = new EffectListeners(plugin, listener);
        when(player.breakBlock(block)).thenAnswer(call -> {
            BlockBreakEvent original = new BlockBreakEvent(block, player);
            if ("earlierNested".equals(outcome)) {
                listener.guardBreak(new BlockBreakEvent(block, player));
            }
            listener.guardBreak(original);
            if ("earlierNested".equals(outcome)) {
                assertTrue(original.isCancelled());
                return false;
            }
            effects.onBlockBreak(original);
            if ("nested".equals(outcome)) {
                BlockBreakEvent nested = new BlockBreakEvent(block, player);
                listener.guardBreak(nested);
                assertTrue(nested.isCancelled());
            }
            List<Item> items = new ArrayList<>(List.of(nativeDrop));
            if ("filtered".equals(outcome)) items.add(filteredDrop);
            BlockDropItemEvent drops = new BlockDropItemEvent(block, empty, player, items);
            listener.onDrops(drops);
            if ("empty".equals(outcome)) drops.getItems().clear();
            if ("spawnDenied".equals(outcome)) when(nativeDrop.isValid()).thenReturn(false);
            if ("filtered".equals(outcome)) drops.getItems().remove(filteredDrop);
            drops.setCancelled("cancelled".equals(outcome));
            if ("finalNoDrops".equals(outcome)) original.setDropItems(false);
            if ("duplicateDrops".equals(outcome)) {
                listener.onDrops(new BlockDropItemEvent(block, empty, player, List.of()));
            }
            if ("invalidated".equals(outcome)) listener.invalidate();
            if ("bonusExpired".equals(outcome)) when(perk.hasEffect(bonusEffect)).thenReturn(false);
            when(block.isEmpty()).thenReturn(true);
            return true;
        });

        listener.onInteract(click());
        runPending();

        verify(world, times(List.of("allowed", "fortune", "filtered").contains(outcome) ? 1 : 0)).dropItemNaturally(any(Location.class), same(bonus));
        verify(world, never()).dropItemNaturally(any(Location.class), same(removedBonus));
        if (List.of("invalidated", "nested", "earlierNested", "duplicateDrops").contains(outcome)) {
            verify(block, never()).setBlockData(any(), anyBoolean());
            assertNotNull(seed.get());
        } else {
            verify(block).setBlockData(sprout, false);
            assertNull(seed.get());
        }
    }

    @ParameterizedTest
    @CsvSource({"Farmer,allow", "Fortune,allow", "Farmer,breakDenied", "Fortune,dropDenied",
            "Farmer,dropDenied", "Fortune,breakDenied", "Farmer,overflow", "Fortune,potato", "Farmer,potatoDenied",
            "Farmer,pickupExpired", "Fortune,potatoSmeltExpired"})
    void automaticPickupPreservesHarvestBonusAndHonorsLateProtection(Effect effect, String outcome) {
        when(perk.hasEffect(effect)).thenReturn(true);
        when(perk.getIncreasePercent(effect)).thenReturn(100.0);
        boolean potato = outcome.startsWith("potato");
        Material cropType = potato ? Material.POTATOES : Material.WHEAT;
        Material dropType = potato ? Material.POTATO : Material.WHEAT;
        if (potato) crop(cropType, dropType, 7);
        when(perk.getBlocks()).thenReturn(new ArrayList<>(List.of(cropType)));
        when(block.getType()).thenReturn(cropType);
        when(plugin.getPerkHandler().effectActive(Effect.AutoPickupItems, uuid.toString(), "farm"))
                .thenReturn(true);
        Perk pickupGrant = dropEffectGrant(Effect.AutoPickupItems, uuid);
        Perk smeltGrant = potato ? dropEffectGrant(Effect.InstantSmelt, uuid) : null;
        if ("potatoSmeltExpired".equals(outcome)) {
            dropEffectGrant(Effect.InstantSmelt, UUID.randomUUID());
        }
        ItemStack nativeStack = stack(dropType, 2);
        ItemStack delivered = nativeStack;
        if (potato) {
            when(plugin.getPerkHandler().effectActive(Effect.InstantSmelt, uuid.toString(), "farm"))
                    .thenReturn(true);
            FurnaceRecipe recipe = mock(FurnaceRecipe.class);
            RecipeChoice input = mock(RecipeChoice.class);
            when(recipe.getInputChoice()).thenReturn(input);
            when(input.test(nativeStack)).thenReturn(true);
            when(recipe.getExperience()).thenReturn(1.0f);
            delivered = stack(Material.BAKED_POTATO, 2);
            when(recipe.getResult()).thenReturn(delivered);
            when(plugin.getServer().recipeIterator()).thenAnswer(call -> List.<Recipe>of(recipe).iterator());
        }
        ItemStack remainder = stack(dropType, 1);
        HashMap<Integer, ItemStack> leftovers = new HashMap<>();
        if ("overflow".equals(outcome)) leftovers.put(0, remainder);
        ItemStack expectedPickup = "potatoSmeltExpired".equals(outcome) ? nativeStack : delivered;
        when(inventory.addItem(expectedPickup)).thenReturn(leftovers);
        doAnswer(call -> {
            if (call.getArgument(0) instanceof BlockPlaceEvent) {
                if ("pickupExpired".equals(outcome)) when(pickupGrant.isActiveAt(anyLong())).thenReturn(false);
                if ("potatoSmeltExpired".equals(outcome)) when(smeltGrant.isActiveAt(anyLong())).thenReturn(false);
            }
            return null;
        }).when(scheduler.lifecycle.manager).callEvent(any());
        Item nativeDrop = mock(Item.class);
        when(nativeDrop.getItemStack()).thenReturn(nativeStack);
        when(nativeDrop.isValid()).thenReturn(true);
        EffectListeners effects = new EffectListeners(plugin, listener);
        when(player.breakBlock(block)).thenAnswer(call -> {
            BlockBreakEvent event = new BlockBreakEvent(block, player);
            listener.guardBreak(event);
            effects.onBlockBreak(event);
            if ("breakDenied".equals(outcome)) {
                event.setCancelled(true);
                return false;
            }
            BlockDropItemEvent drops = new BlockDropItemEvent(block, empty, player, List.of(nativeDrop));
            effects.onBlockDropItem(drops);
            assertFalse(drops.isCancelled(), "pickup must wait for the final drop decision");
            if (outcome.endsWith("Denied")) drops.setCancelled(true);
            listener.onDrops(drops);
            when(block.isEmpty()).thenReturn(true);
            return true;
        });

        listener.onInteract(click());
        runPending();

        if (outcome.endsWith("Denied")) {
            verify(inventory, never()).addItem(any(ItemStack.class));
            verify(nativeDrop, never()).remove();
            verify(player, never()).giveExp(anyInt());
            verify(world, never()).dropItemNaturally(any(Location.class), any(ItemStack.class));
        } else if ("pickupExpired".equals(outcome)) {
            verify(inventory, never()).addItem(any(ItemStack.class));
            verify(nativeDrop, never()).remove();
            verify(world).dropItemNaturally(any(Location.class), same(nativeStack));
        } else {
            var delivery = inOrder(inventory);
            delivery.verify(inventory).setItem(1, null);
            delivery.verify(inventory).addItem(expectedPickup);
            if ("overflow".equals(outcome)) {
                verify(nativeDrop, never()).remove();
                verify(nativeDrop).setItemStack(remainder);
            } else {
                verify(nativeDrop).remove();
            }
            verify(world).dropItemNaturally(any(Location.class), same(nativeStack));
            if (potato && !"potatoSmeltExpired".equals(outcome)) verify(player).giveExp(2);
            else verify(player, never()).giveExp(anyInt());
            assertEquals(2, nativeStack.getAmount());
        }
    }

    private Perk dropEffectGrant(Effect effect, UUID owner) {
        Perk grant = mock(Perk.class);
        when(grant.hasEffect(effect)).thenReturn(true);
        when(grant.getEffects()).thenReturn(new ArrayList<>(List.of(effect)));
        when(grant.isActiveAt(anyLong())).thenReturn(true);
        when(grant.getEffectedPlayers()).thenReturn(new ArrayList<>(List.of(owner.toString())));
        when(grant.isNotInDisabledWorld("farm")).thenReturn(true);
        active.add(grant);
        return grant;
    }

    @ParameterizedTest
    @CsvSource({"Farmer,false", "Farmer,true", "Fortune,false", "Fortune,true"})
    void nativeBonusPolicyDefaultsToAllowAndOnlySuppressesSelectedEffect(Effect effect, boolean selected)
            throws ReflectiveOperationException {
        var handleBreak = selected
                ? RightClickHarvest.class.getDeclaredMethod("handleBreak", BlockBreakEvent.class, Set.class)
                : RightClickHarvest.class.getDeclaredMethod("handleBreak", BlockBreakEvent.class);
        handleBreak.setAccessible(true);
        when(perk.hasEffect(effect)).thenReturn(true);
        when(perk.getIncreasePercent(effect)).thenReturn(100.0);
        when(perk.getBlocks()).thenReturn(new ArrayList<>(List.of(Material.WHEAT)));
        when(block.getType()).thenReturn(Material.WHEAT);
        Item nativeDrop = mock(Item.class);
        ItemStack stack = stack(Material.WHEAT, 1);
        when(nativeDrop.getItemStack()).thenReturn(stack);
        when(nativeDrop.isValid()).thenReturn(true);
        when(player.breakBlock(block)).thenAnswer(call -> {
            BlockBreakEvent event = new BlockBreakEvent(block, player);
            listener.guardBreak(event);
            assertEquals(true, selected ? handleBreak.invoke(listener, event, Set.of(effect))
                    : handleBreak.invoke(listener, event));
            listener.onDrops(new BlockDropItemEvent(block, empty, player, List.of(nativeDrop)));
            when(block.isEmpty()).thenReturn(true);
            return true;
        });

        listener.onInteract(click());
        runPending();

        verify(world, times(selected ? 0 : 1)).dropItemNaturally(any(Location.class), same(stack));
        verify(player).breakBlock(block);
        verify(block).setBlockData(sprout, false);
        assertNull(seed.get());
    }

    private static final String REPLANT_VALIDATION = "MCPerks.ReplantValidation";

    @ParameterizedTest
    @ValueSource(strings = {"allow", "cancel", "exception", "nested"})
    void placementNotificationScopesOnlyItsOwnMarker(String outcome) throws ReflectiveOperationException {
        Plugin foreignPlugin = mock(Plugin.class);
        MetadataValue foreign = mock(MetadataValue.class);
        MetadataValue previous = mock(MetadataValue.class);
        Event unrelated = mock(BlockPlaceEvent.class);
        when(foreign.getOwningPlugin()).thenReturn(foreignPlugin);
        when(previous.getOwningPlugin()).thenReturn(plugin);
        when(previous.value()).thenReturn(unrelated);
        var own = new AtomicReference<MetadataValue>(previous);
        when(player.getMetadata(REPLANT_VALIDATION)).thenAnswer(call ->
                own.get() == null ? List.of(foreign) : List.of(foreign, own.get()));
        doAnswer(call -> {
            own.set(call.getArgument(1));
            return null;
        }).when(player).setMetadata(eq(REPLANT_VALIDATION), any(MetadataValue.class));
        doAnswer(call -> {
            own.set(null);
            return null;
        }).when(player).removeMetadata(REPLANT_VALIDATION, plugin);
        BlockPlaceEvent nested = new BlockPlaceEvent(block, empty, block, seed.get(), player, true, EquipmentSlot.HAND);
        doAnswer(call -> {
            if (call.getArgument(0) instanceof BlockPlaceEvent event) {
                assertSame(plugin, own.get().getOwningPlugin());
                assertSame(event, own.get().value());
                assertTrue(player.getMetadata(REPLANT_VALIDATION).contains(foreign));
                if (event != nested && "nested".equals(outcome)) {
                    var notify = RightClickHarvest.class.getDeclaredMethod("notifyReplant", BlockPlaceEvent.class);
                    notify.setAccessible(true);
                    notify.invoke(listener, nested);
                    assertSame(event, own.get().value());
                } else if ("exception".equals(outcome)) {
                    throw new IllegalStateException("placement callback failed");
                } else if ("cancel".equals(outcome)) {
                    event.setCancelled(true);
                }
            }
            return null;
        }).when(scheduler.lifecycle.manager).callEvent(any());

        listener.onInteract(click());
        if ("exception".equals(outcome)) assertThrows(IllegalStateException.class, this::runPending);
        else runPending();

        assertSame(previous, own.get());
        assertTrue(player.getMetadata(REPLANT_VALIDATION).contains(foreign));
        boolean rejected = "cancel".equals(outcome) || "exception".equals(outcome);
        verify(empty, times(rejected ? 1 : 0)).update(true, false);
        assertEquals(rejected, seed.get() != null);
    }

    @ParameterizedTest
    @ValueSource(strings = {"absent", "disabled", "effect", "world", "tool", "block", "enchant"})
    void freshClickAfterReloadUsesCurrentDefinition(String restriction) {
        listener.invalidate();
        Perk updated = harvestDefinition();
        switch (restriction) {
            case "absent" -> definition.set(null);
            case "disabled" -> when(updated.isEnabled()).thenReturn(false);
            case "effect" -> when(updated.hasEffect(Effect.RightClickHarvest)).thenReturn(false);
            case "world" -> when(updated.isNotInDisabledWorld("farm")).thenReturn(false);
            case "tool" -> when(updated.getWhitelistedTools())
                    .thenReturn(new ArrayList<>(List.of(Material.DIAMOND_HOE)));
            case "block" -> when(updated.getBlacklistedBlocks())
                    .thenReturn(new ArrayList<>(List.of(Material.WHEAT)));
            case "enchant" -> when(updated.getRequiredEnchants())
                    .thenReturn(new HashMap<>(java.util.Map.of("invalid key", 1)));
            default -> fail(restriction);
        }

        listener.onInteract(click());

        assertTrue(scheduler.timers.isEmpty());
        verify(player, never()).breakBlock(block);
        assertNotNull(seed.get());
    }

    @Test void reloadAllowsRelaxedRestrictionsWithoutReplacingOrExtendingGrant() {
        when(perk.isNotInDisabledWorld("farm")).thenReturn(false);
        when(perk.getWhitelistedTools()).thenReturn(new ArrayList<>(List.of(Material.DIAMOND_HOE)));
        when(perk.getBlacklistedBlocks()).thenReturn(new ArrayList<>(List.of(Material.WHEAT)));
        listener.invalidate();
        Perk updated = harvestDefinition();

        listener.onInteract(click());
        runPending();

        assertSame(perk, active.getFirst());
        verify(perk, atLeastOnce()).isActiveAt(anyLong());
        verify(perk, never()).setActive(anyBoolean());
        verify(perk, never()).setExperation(any(), anyLong());
        verify(updated, never()).isActiveAt(anyLong());
        verify(player).breakBlock(block);
        assertNull(seed.get());

        when(perk.isActiveAt(anyLong())).thenReturn(false);
        when(block.getBlockData()).thenReturn(crop);
        crop(Material.WHEAT, Material.WHEAT_SEEDS, 7);
        listener.onInteract(click());
        assertTrue(scheduler.timers.isEmpty());
        assertNotNull(seed.get());
    }

    @ParameterizedTest
    @ValueSource(strings = {"queued", "canBuild", "place"})
    void tightenedDefinitionStopsDeferredOrInFlightReplant(String whenChanged) {
        listener.onInteract(click());
        if ("queued".equals(whenChanged)) {
            Perk updated = harvestDefinition();
            when(updated.isEnabled()).thenReturn(false);
        } else {
            doAnswer(call -> {
                Event event = call.getArgument(0);
                if (("canBuild".equals(whenChanged) && event instanceof BlockCanBuildEvent)
                        || ("place".equals(whenChanged) && event instanceof BlockPlaceEvent)) {
                    definition.set(null);
                }
                return null;
            }).when(scheduler.lifecycle.manager).callEvent(any());
        }

        runPending();

        verify(player, times("queued".equals(whenChanged) ? 0 : 1)).breakBlock(block);
        verify(empty, times("place".equals(whenChanged) ? 1 : 0)).update(true, false);
        assertNotNull(seed.get());
    }

    private Perk harvestDefinition() {
        Perk current = mock(Perk.class);
        when(current.isEnabled()).thenReturn(true);
        when(current.hasEffect(Effect.RightClickHarvest)).thenReturn(true);
        when(current.isNotInDisabledWorld("farm")).thenReturn(true);
        definition.set(current);
        return current;
    }

    private void crop(Material cropType, Material seedType, int maxAge) {
        when(crop.getMaterial()).thenReturn(cropType);
        when(sprout.getMaterial()).thenReturn(cropType);
        when(crop.getMaximumAge()).thenReturn(maxAge);
        when(crop.getAge()).thenReturn(maxAge);
        ItemStack original = stack(seedType, 1);
        ItemStack remainder = stack(seedType, 1);
        ItemStack placed = stack(seedType, 1);
        when(original.clone()).thenReturn(original, remainder, placed, original);
        seed.set(original);
    }

    private PlayerInteractEvent click() {
        PlayerInteractEvent event = mock(PlayerInteractEvent.class);
        when(event.getAction()).thenReturn(Action.RIGHT_CLICK_BLOCK);
        when(event.getHand()).thenReturn(EquipmentSlot.HAND);
        when(event.getClickedBlock()).thenReturn(block);
        when(event.getPlayer()).thenReturn(player);
        when(event.useInteractedBlock()).thenReturn(Event.Result.DEFAULT);
        when(event.useItemInHand()).thenReturn(Event.Result.DEFAULT);
        return event;
    }

    private void runPending() {
        Runnable task = scheduler.timers.poll();
        assertNotNull(task);
        task.run();
    }

    private static ItemStack stack(Material type, int amount) {
        ItemStack stack = mock(ItemStack.class);
        when(stack.getType()).thenReturn(type);
        when(stack.getAmount()).thenReturn(amount);
        when(stack.clone()).thenReturn(stack);
        doAnswer(call -> {
            int updated = call.getArgument(0);
            when(stack.getAmount()).thenReturn(updated);
            return null;
        }).when(stack).setAmount(anyInt());
        return stack;
    }
}
