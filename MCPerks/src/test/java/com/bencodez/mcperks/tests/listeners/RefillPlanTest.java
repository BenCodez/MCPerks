package com.bencodez.mcperks.tests.listeners;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import java.util.Objects;
import java.util.logging.Logger;
import org.bukkit.*;
import org.bukkit.inventory.*;
import org.bukkit.inventory.meta.ItemMeta;
import org.junit.jupiter.api.*;
class RefillPlanTest {
    private PlayerInventory inventory;
    private ItemStack[] slots;
    private int selected;
    @BeforeAll static void server() {
        Server server = Bukkit.getServer();
        if (server == null) {
            server = mock(Server.class); when(server.getLogger()).thenReturn(Logger.getLogger("MCPerks-test")); Bukkit.setServer(server);
        }
        if (server.getItemFactory() == null) {
            ItemFactory factory = mock(ItemFactory.class); when(server.getItemFactory()).thenReturn(factory);
            when(factory.equals(nullable(ItemMeta.class), nullable(ItemMeta.class))).thenAnswer(i -> Objects.equals(i.getArgument(0), i.getArgument(1)));
            when(factory.isApplicable(any(ItemMeta.class), any(Material.class))).thenReturn(true);
            when(factory.asMetaFor(any(ItemMeta.class), any(Material.class))).thenAnswer(i -> i.getArgument(0));
        }
    }
    @BeforeEach void setup() {
        slots = new ItemStack[41]; selected = 0; inventory = mock(PlayerInventory.class);
        when(inventory.getHeldItemSlot()).thenAnswer(i -> selected);
        when(inventory.getItem(anyInt())).thenAnswer(i -> slots[i.getArgument(0, Integer.class)]);
        doAnswer(i -> { slots[i.getArgument(0, Integer.class)] = i.getArgument(1); return null; }).when(inventory).setItem(anyInt(), nullable(ItemStack.class));
    }

    private Object capture(PlayerInventory inv, EquipmentSlot hand, ItemStack placed) {
        try {
            var m = Class.forName("com.bencodez.mcperks.listeners.RefillPlan").getDeclaredMethod("capture", PlayerInventory.class, EquipmentSlot.class, ItemStack.class);
            m.setAccessible(true); return m.invoke(null, inv, hand, placed);
        } catch (ReflectiveOperationException e) { throw new AssertionError(e); }
    }
    private boolean apply(Object plan) {
        try { var m = plan.getClass().getDeclaredMethod("apply"); m.setAccessible(true); return (boolean)m.invoke(plan); }
        catch (ReflectiveOperationException e) { throw new AssertionError(e); }
    }
    private ItemStack stack(int amount) { return new ItemStack(Material.STONE, amount); }
    @Test void offhandCanTransferMatchingMainHandStack() {
        slots[0] = stack(8); Object plan = capture(inventory, EquipmentSlot.OFF_HAND, stack(1)); assertNotNull(plan);
        assertTrue(apply(plan)); assertNull(slots[0]); assertEquals(8, slots[40].getAmount());
        assertFalse(apply(plan)); // repeated callback cannot move another stack
    }
    @Test void offhandRefillPreservesCustomMetadataAndNeverOverwritesAReplacement() {
        ItemMeta metadata = mock(org.bukkit.inventory.meta.Damageable.class);
        when(metadata.clone()).thenReturn(metadata);
        when(metadata.hasCustomModelData()).thenReturn(true);
        when(metadata.getCustomModelData()).thenReturn(1234);
        ItemStack custom = stack(4); custom.setItemMeta(metadata);
        slots[2] = custom;
        ItemStack placed = custom.clone(); placed.setAmount(1);
        Object plan = capture(inventory, EquipmentSlot.OFF_HAND, placed);
        assertNotNull(plan);
        slots[40] = new ItemStack(Material.DIRT, 1);
        assertFalse(apply(plan)); assertEquals(4, slots[2].getAmount());
        slots[40] = null;
        assertTrue(apply(plan));
        assertTrue(placed.isSimilar(slots[40]));
        assertEquals(1234, slots[40].getItemMeta().getCustomModelData());
        assertEquals(4, slots[40].getAmount()); assertNull(slots[2]);
        assertFalse(apply(plan)); assertNull(slots[2]);
    }
    @Test void lastSourceItemIsRemovedAndMainHandRefillsAfterVanillaConsumption() {
        slots[0] = stack(1); slots[2] = stack(1);
        Object plan = capture(inventory, EquipmentSlot.HAND, slots[0]);
        assertFalse(apply(plan)); slots[0] = null;
        assertTrue(apply(plan)); assertNull(slots[2]); assertEquals(1, slots[0].getAmount());
    }
    @Test void sourceCountAndMetadataChangesAreRejectedBeforeAnyMutation() {
        slots[2] = stack(8); Object plan = capture(inventory, EquipmentSlot.HAND, stack(1)); assertNotNull(plan);
        slots[2].setAmount(7); assertFalse(apply(plan)); verify(inventory, never()).setItem(anyInt(), nullable(ItemStack.class));
        slots[2] = stack(8); plan = capture(inventory, EquipmentSlot.HAND, stack(1));
        org.bukkit.inventory.meta.Damageable metadata = mock(org.bukkit.inventory.meta.Damageable.class); when(metadata.clone()).thenReturn(metadata); slots[2].setItemMeta(metadata);
        assertFalse(apply(plan)); verify(inventory, never()).setItem(anyInt(), nullable(ItemStack.class));
    }
    @Test void changedHotbarSlotAndOccupiedDestinationCannotRefill() {
        slots[2] = stack(8); Object plan = capture(inventory, EquipmentSlot.HAND, stack(1));
        selected = 1; assertFalse(apply(plan)); selected = 0; slots[0] = stack(1); assertFalse(apply(plan));
        verify(inventory, never()).setItem(anyInt(), nullable(ItemStack.class));
    }
    @Test void differentMaterialsAndArmorAreNeverSources() {
        slots[2] = new ItemStack(Material.DIRT, 4); slots[36] = stack(4);
        assertNull(capture(inventory, EquipmentSlot.HAND, stack(1)));
    }
}
