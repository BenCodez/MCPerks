package com.bencodez.mcperks.tests.listeners;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import java.util.*;
import java.util.logging.Logger;
import org.bukkit.*;
import org.bukkit.entity.Player;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.inventory.*;
import org.bukkit.inventory.meta.ItemMeta;
import org.junit.jupiter.api.*;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.mockito.MockedStatic;
import com.bencodez.mcperks.MCPerksMain;
import com.bencodez.mcperks.listeners.AutoBlockRefillListener;
import com.bencodez.mcperks.perk.*;
import com.bencodez.mcperks.perk.Effect;
import java.util.concurrent.CopyOnWriteArrayList;
import com.bencodez.mcperks.scheduling.OwnerTasks;
import com.bencodez.mcperks.tests.scheduling.OwnerTaskHarness;

class AutoBlockRefillTest {
    private final UUID id = UUID.randomUUID();
    private MCPerksMain plugin;
    private Player player;
    private PlayerInventory inventory;
    private ItemStack[] slots;
    private int selected;
    private Perk perk;
    private CopyOnWriteArrayList<Perk> active;
    private BlockPlaceEvent event;
    private AutoBlockRefillListener listener;
    private OwnerTaskHarness scheduler;
    private MockedStatic<Bukkit> bukkit;

    @BeforeAll static void items() { RefillPlanTest.server(); }

    @BeforeEach void setup() {
        plugin = mock(MCPerksMain.class); when(plugin.isEnabled()).thenReturn(true);
        player = mock(Player.class); when(player.getUniqueId()).thenReturn(id);
        when(player.isOnline()).thenReturn(true); when(player.getGameMode()).thenReturn(GameMode.SURVIVAL);
        World world = mock(World.class); when(world.getName()).thenReturn("world"); when(player.getWorld()).thenReturn(world);
        inventory = mock(PlayerInventory.class); when(player.getInventory()).thenReturn(inventory);
        slots = new ItemStack[41]; selected = 0;
        slots[0] = new ItemStack(Material.STONE, 1); slots[2] = new ItemStack(Material.STONE, 16);
        when(inventory.getHeldItemSlot()).thenAnswer(i -> selected);
        when(inventory.getItem(anyInt())).thenAnswer(i -> slots[i.getArgument(0, Integer.class)]);
        doAnswer(i -> { slots[i.getArgument(0, Integer.class)] = i.getArgument(1); return null; })
                .when(inventory).setItem(anyInt(), nullable(ItemStack.class));
        var handler = mock(PerkHandler.class); when(plugin.getPerkHandler()).thenReturn(handler);
        perk = mock(Perk.class); when(perk.isActive()).thenReturn(true); when(perk.getActiveDeadline()).thenReturn(Long.MAX_VALUE);
        when(perk.isEnabled()).thenReturn(true); when(perk.getPerk()).thenReturn("refill");
        when(handler.getPerk("refill")).thenReturn(perk);
        when(perk.hasEffect(Effect.AutoBlockRefill)).thenReturn(true);
        when(perk.getPerkType()).thenReturn(PerkSystemType.PLAYER);
        when(perk.getEffectedPlayers()).thenReturn(new ArrayList<>(List.of(id.toString())));
        when(perk.isNotInDisabledWorld(anyString())).thenReturn(true);
        when(perk.getWhitelistedBlocks()).thenReturn(new ArrayList<>());
        when(perk.getBlacklistedBlocks()).thenReturn(new ArrayList<>());
        when(perk.getWhitelistedTools()).thenReturn(new ArrayList<>());
        when(perk.getRequiredEnchants()).thenReturn(new HashMap<>());
        active = new CopyOnWriteArrayList<>(List.of(perk)); when(handler.getActivePerks()).thenReturn(active);
        event = mock(BlockPlaceEvent.class); when(event.getPlayer()).thenReturn(player);
        when(event.getItemInHand()).thenReturn(slots[0]); when(event.getHand()).thenReturn(EquipmentSlot.HAND);
        when(event.canBuild()).thenReturn(true);
        var block = mock(org.bukkit.block.Block.class); when(block.getType()).thenReturn(Material.STONE);
        when(event.getBlockPlaced()).thenReturn(block);
        scheduler = new OwnerTaskHarness(plugin, player);
        bukkit = mockStatic(Bukkit.class, CALLS_REAL_METHODS); bukkit.when(() -> Bukkit.getPlayer(id)).thenReturn(player);
        listener = new AutoBlockRefillListener(plugin);
    }
    @AfterEach void close() { bukkit.close(); OwnerTasks.shutdown(plugin); }
    private void admit() { listener.place(event); assertEquals(1, scheduler.timers.size()); }
    private void consumeAndRun() { slots[event.getHand() == EquipmentSlot.OFF_HAND ? 40 : 0] = null; scheduler.timers.remove().run(); }
    private void unchangedSource() { assertNotNull(slots[2], "source stack must remain present"); assertEquals(16, slots[2].getAmount()); }

    @Test void harvestValidationCannotRefillButTheNextRealPlacementCan() throws Exception {
        // This branch also builds independently of the harvest feature.
        Assumptions.assumeTrue(Effect.fromString("RightClickHarvest") != null);
        var type = Class.forName("com.bencodez.mcperks.listeners.RightClickHarvest");
        var harvest = type.getConstructor(MCPerksMain.class).newInstance(plugin);
        var notify = type.getDeclaredMethod("notifyReplant", BlockPlaceEvent.class);
        notify.setAccessible(true);
        String key = "MCPerks.ReplantValidation";
        var markers = new ArrayList<org.bukkit.metadata.MetadataValue>();
        when(player.getMetadata(key)).thenReturn(markers);
        doAnswer(call -> { markers.add(call.getArgument(1)); return null; })
                .when(player).setMetadata(eq(key), any(org.bukkit.metadata.MetadataValue.class));
        doAnswer(call -> { markers.clear(); return null; }).when(player).removeMetadata(key, plugin);
        doAnswer(call -> {
            assertSame(event, markers.get(0).value());
            listener.place(event);
            return null;
        }).when(scheduler.lifecycle.manager).callEvent(event);
        notify.invoke(harvest, event);
        verify(scheduler.lifecycle.manager).callEvent(event);
        assertTrue(markers.isEmpty());
        assertTrue(scheduler.timers.isEmpty());
        unchangedSource();
        admit();
        consumeAndRun();
        assertNull(slots[2]);
        assertEquals(16, slots[0].getAmount());
    }

    @Test void movesWholeStackAfterVanillaConsumptionOnlyOnce() {
        admit(); Runnable callback = scheduler.timers.remove(); slots[0] = null;
        callback.run(); assertNull(slots[2]); assertEquals(16, slots[0].getAmount());
        callback.run(); assertEquals(16, slots[0].getAmount());
    }
    @Test void supportsOffhand() {
        slots[40] = new ItemStack(Material.STONE, 1); slots[0] = new ItemStack(Material.DIRT, 3);
        when(event.getHand()).thenReturn(EquipmentSlot.OFF_HAND); when(event.getItemInHand()).thenReturn(slots[40]);
        admit(); consumeAndRun(); assertNull(slots[2]); assertEquals(16, slots[40].getAmount()); assertEquals(3, slots[0].getAmount());
    }
    @Test void neverOverwritesAnOccupiedDestination() { admit(); scheduler.timers.remove().run(); unchangedSource(); assertEquals(1, slots[0].getAmount()); }
    @Test void initialCancellationOrBuildDenialSchedulesNothing() {
        when(event.isCancelled()).thenReturn(true); listener.place(event); assertTrue(scheduler.timers.isEmpty());
        when(event.isCancelled()).thenReturn(false); when(event.canBuild()).thenReturn(false); listener.place(event); assertTrue(scheduler.timers.isEmpty());
    }
    @Test void lateCancellationStopsTransfer() { admit(); when(event.isCancelled()).thenReturn(true); consumeAndRun(); unchangedSource(); }
    @Test void reloadRetiresAdmittedTransfer() { admit(); listener.reload(); consumeAndRun(); unchangedSource(); }
    @Test void expiryOrRemovalStopsTransfer() { admit(); when(perk.isActive()).thenReturn(false); consumeAndRun(); unchangedSource(); }
    @Test void replacementPerkIsNotTheAdmittedPerk() { admit(); active.clear(); active.add(mock(Perk.class)); consumeAndRun(); unchangedSource(); }
    @Test void disabledWorldStopsTransfer() { admit(); when(perk.isNotInDisabledWorld("world")).thenReturn(false); consumeAndRun(); unchangedSource(); }
    @Test void worldChangeStopsTransfer() { admit(); when(player.getWorld()).thenReturn(mock(World.class)); consumeAndRun(); unchangedSource(); }
    @Test void disconnectOrNewSessionStopsTransfer() { admit(); bukkit.when(() -> Bukkit.getPlayer(id)).thenReturn(mock(Player.class)); consumeAndRun(); unchangedSource(); }
    @Test void selectedSlotChangeStopsOffhandTransferToo() {
        when(event.getHand()).thenReturn(EquipmentSlot.OFF_HAND); admit(); selected = 1; consumeAndRun(); unchangedSource();
    }
    @Test void inventoryReplacementStopsTransfer() { admit(); when(player.getInventory()).thenReturn(mock(PlayerInventory.class)); consumeAndRun(); unchangedSource(); }
    @Test void sourceChangeStopsTransfer() { admit(); slots[2].setAmount(15); consumeAndRun(); assertEquals(15, slots[2].getAmount()); }
    @Test void eligibilityRemovalStopsTransfer() { admit(); perk.getEffectedPlayers().clear(); consumeAndRun(); unchangedSource(); }
    @Test void noConfiguredEffectOrWrongModeHasNoSideEffect() {
        when(perk.hasEffect(Effect.AutoBlockRefill)).thenReturn(false); listener.place(event); assertTrue(scheduler.timers.isEmpty());
        when(perk.hasEffect(Effect.AutoBlockRefill)).thenReturn(true); when(player.getGameMode()).thenReturn(GameMode.CREATIVE); listener.place(event); assertTrue(scheduler.timers.isEmpty());
    }
    @Test void blockAndToolRestrictionsAreRechecked() {
        admit(); perk.getBlacklistedBlocks().add(Material.STONE); consumeAndRun(); unchangedSource();
    }
    @Test void malformedEnchantmentConfigurationFailsClosed() {
        perk.getRequiredEnchants().put("invalid key!", 1); listener.place(event); assertTrue(scheduler.timers.isEmpty()); unchangedSource();
    }
    @Test void permissionScopeRechecksAuthorization() {
        when(perk.getPerkType()).thenReturn(PerkSystemType.PERMISSION);
        when(perk.getAudiencePermission()).thenReturn("refill.audience");
        when(player.hasPermission("refill.audience")).thenReturn(true); admit();
        when(player.hasPermission("refill.audience")).thenReturn(false); consumeAndRun(); unchangedSource();
    }
    @Test void pluginShutdownRetiresTransfer() { admit(); OwnerTasks.shutdown(plugin); consumeAndRun(); unchangedSource(); }
    @Test void lateBuildDenialStopsTransfer() { admit(); when(event.canBuild()).thenReturn(false); consumeAndRun(); unchangedSource(); }
    @Test void whitelistedBlockAndPlacedItemAreRequired() {
        perk.getWhitelistedBlocks().add(Material.DIRT); listener.place(event); assertTrue(scheduler.timers.isEmpty());
        perk.getWhitelistedBlocks().clear(); perk.getWhitelistedTools().add(Material.DIRT);
        listener.place(event); assertTrue(scheduler.timers.isEmpty()); unchangedSource();
    }
    @Test void disconnectedPlayerStopsTransfer() { admit(); when(player.isOnline()).thenReturn(false); consumeAndRun(); unchangedSource(); }
    private void hand(EquipmentSlot hand) {
        when(event.getHand()).thenReturn(hand);
        if (hand == EquipmentSlot.OFF_HAND) { slots[0] = new ItemStack(Material.DIRT, 3); slots[40] = new ItemStack(Material.STONE, 1); when(event.getItemInHand()).thenReturn(slots[40]); }
    }
    @ParameterizedTest @EnumSource(value=EquipmentSlot.class, names={"HAND", "OFF_HAND"})
    void cancellationPreservesInventoryAndRepeatedCallbackDoesNothing(EquipmentSlot hand) {
        hand(hand); admit(); Runnable callback = scheduler.timers.remove(); when(event.isCancelled()).thenReturn(true);
        callback.run(); callback.run(); unchangedSource(); verify(inventory, never()).setItem(anyInt(), nullable(ItemStack.class));
    }
    @ParameterizedTest @EnumSource(value=EquipmentSlot.class, names={"HAND", "OFF_HAND"})
    void creativeAfterAdmissionCannotRefill(EquipmentSlot hand) {
        hand(hand); admit(); Runnable callback = scheduler.timers.remove(); when(player.getGameMode()).thenReturn(GameMode.CREATIVE);
        callback.run(); callback.run(); unchangedSource(); verify(inventory, never()).setItem(anyInt(), nullable(ItemStack.class));
    }
    @ParameterizedTest @EnumSource(value=EquipmentSlot.class, names={"HAND", "OFF_HAND"})
    void destinationReplacementRetainsItsExactIdentity(EquipmentSlot hand) {
        hand(hand); admit(); Runnable callback = scheduler.timers.remove(); ItemStack replacement = new ItemStack(Material.DIRT,3);
        slots[hand == EquipmentSlot.HAND ? 0 : 40] = replacement; callback.run(); callback.run();
        assertSame(replacement, slots[hand == EquipmentSlot.HAND ? 0 : 40]); unchangedSource(); verify(inventory, never()).setItem(anyInt(), nullable(ItemStack.class));
    }
    @ParameterizedTest @EnumSource(value=EquipmentSlot.class, names={"HAND", "OFF_HAND"})
    void successfulWholeStackReplayCannotDuplicateOrScheduleAgain(EquipmentSlot hand) {
        hand(hand); admit(); Runnable callback=scheduler.timers.remove(); slots[hand == EquipmentSlot.HAND ? 0 : 40]=null;
        callback.run(); callback.run(); assertNull(slots[2]); assertEquals(16,slots[hand == EquipmentSlot.HAND ? 0 : 40].getAmount());
        assertTrue(scheduler.timers.isEmpty()); verify(inventory,times(2)).setItem(anyInt(), nullable(ItemStack.class));
    }
    @Test void currentDefinitionWithoutEffectRejectsFreshPlacementEvenWhileOldCloneIsActive() {
        var definition = mock(Perk.class); when(definition.isEnabled()).thenReturn(true);
        when(plugin.getPerkHandler().getPerk("refill")).thenReturn(definition);
        listener.reload(); listener.place(event); assertTrue(scheduler.timers.isEmpty()); unchangedSource();
    }
    @Test void grantDeadlineRejectsBeforeTimerClearsActive() {
        admit(); when(perk.getActiveDeadline()).thenReturn(System.currentTimeMillis()-1);
        consumeAndRun(); unchangedSource(); assertTrue(perk.isActive());
    }
    @Test void foreverGrantKeepsItsOriginalDeadlineWhenDefinitionDurationChanges() {
        when(perk.getActiveDeadline()).thenReturn(-1L); admit(); consumeAndRun(); assertNull(slots[2]);
    }
    private Perk currentDefinition(boolean worldAllowed) {
        Perk current=mock(Perk.class);
        when(current.isEnabled()).thenReturn(true); when(current.hasEffect(Effect.AutoBlockRefill)).thenReturn(true);
        when(current.isNotInDisabledWorld("world")).thenReturn(worldAllowed);
        when(current.getWhitelistedBlocks()).thenReturn(new ArrayList<>());
        when(current.getBlacklistedBlocks()).thenReturn(new ArrayList<>());
        when(current.getWhitelistedTools()).thenReturn(new ArrayList<>());
        when(current.getRequiredEnchants()).thenReturn(new HashMap<>());
        when(plugin.getPerkHandler().getPerk("refill")).thenReturn(current);
        return current;
    }
    @Test void reloadLooseningWorldRestrictionUsesNewDefinitionAndPreservesGrantDeadline() {
        long deadline=System.currentTimeMillis()+60000;
        when(perk.getActiveDeadline()).thenReturn(deadline);
        when(perk.isNotInDisabledWorld("world")).thenReturn(false);
        currentDefinition(true); listener.reload(); admit(); consumeAndRun();
        assertNull(slots[2]); assertEquals(16,slots[0].getAmount());
        assertEquals(deadline,perk.getActiveDeadline()); verify(perk,never()).setExperation(any(),anyLong());
    }
    @Test void reloadTighteningWorldRestrictionUsesNewDefinitionAndPreservesGrantDeadline() {
        long deadline=System.currentTimeMillis()+60000;
        when(perk.getActiveDeadline()).thenReturn(deadline);
        currentDefinition(false); listener.reload(); listener.place(event);
        assertTrue(scheduler.timers.isEmpty()); unchangedSource();
        assertEquals(deadline,perk.getActiveDeadline()); verify(perk,never()).setExperation(any(),anyLong());
    }
}
