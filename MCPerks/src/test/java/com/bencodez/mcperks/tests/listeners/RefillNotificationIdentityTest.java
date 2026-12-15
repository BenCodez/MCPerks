package com.bencodez.mcperks.tests.listeners;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import java.util.List;
import org.bukkit.Material;
import org.bukkit.block.Block;
import org.bukkit.entity.Player;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.block.BlockMultiPlaceEvent;
import org.bukkit.inventory.*;
import org.bukkit.metadata.MetadataValue;
import org.bukkit.plugin.Plugin;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import com.bencodez.mcperks.MCPerksMain;
import com.bencodez.mcperks.listeners.AutoBlockRefillListener;
import com.bencodez.mcperks.tests.scheduling.OwnerTaskHarness;

class RefillNotificationIdentityTest {
    private Object field(Object o,String name)throws Exception {var f=o.getClass().getDeclaredField(name);f.setAccessible(true);return f.get(o);}
    @ParameterizedTest @CsvSource({
        "HAND,false,none", "OFF_HAND,false,none", "HAND,true,none", "OFF_HAND,true,none",
        "HAND,false,ownSame", "OFF_HAND,false,ownSame", "HAND,true,ownSame", "OFF_HAND,true,ownSame",
        "HAND,false,ownOther", "OFF_HAND,false,ownOther", "HAND,true,ownOther", "OFF_HAND,true,ownOther",
        "HAND,false,foreign", "OFF_HAND,false,foreign", "HAND,true,foreign", "OFF_HAND,true,foreign"})
    void onlyExactOwnNotificationIsExcluded(EquipmentSlot hand,boolean subclass,String scope)throws Exception {
        RefillPlanTest.server();var f=new AutoBlockRefillTest();f.setup();
        try {
            var plugin=(MCPerksMain)field(f,"plugin");var player=(Player)field(f,"player");
            var refill=(AutoBlockRefillListener)field(f,"listener");var scheduler=(OwnerTaskHarness)field(f,"scheduler");
            var inventory=(PlayerInventory)field(f,"inventory");var slots=(ItemStack[])field(f,"slots");
            int dest=hand==EquipmentSlot.HAND?0:40;
            slots[0]=hand==EquipmentSlot.HAND?new ItemStack(Material.WHEAT_SEEDS,1):new ItemStack(Material.IRON_HOE,1);
            slots[40]=hand==EquipmentSlot.OFF_HAND?new ItemStack(Material.WHEAT_SEEDS,1):null;
            slots[2]=new ItemStack(Material.WHEAT_SEEDS,15);
            BlockPlaceEvent event=subclass?mock(BlockMultiPlaceEvent.class):mock(BlockPlaceEvent.class);
            when(event.getPlayer()).thenReturn(player);when(event.getHand()).thenReturn(hand);when(event.canBuild()).thenReturn(true);
            when(event.getItemInHand()).thenReturn(slots[dest]);Block block=mock(Block.class);when(block.getType()).thenReturn(Material.WHEAT);when(event.getBlockPlaced()).thenReturn(block);
            if(!scope.equals("none")) {
                MetadataValue marker=mock(MetadataValue.class);
                when(marker.getOwningPlugin()).thenReturn(scope.equals("foreign")?mock(Plugin.class):plugin);
                when(marker.value()).thenReturn(scope.equals("ownOther")?mock(BlockPlaceEvent.class):event);
                when(player.getMetadata("MCPerks.ReplantValidation")).thenReturn(List.of(marker));
            }
            refill.place(event);
            if(scope.equals("ownSame")) {
                assertTrue(scheduler.timers.isEmpty());verify(inventory,never()).setItem(anyInt(),nullable(ItemStack.class));
                assertEquals(15,slots[2].getAmount());assertEquals(1,slots[dest].getAmount());
            } else {
                assertEquals(1,scheduler.timers.size(),"absent/foreign/unrelated outer event must preserve real placements");
                slots[dest]=null;Runnable callback=scheduler.timers.remove();callback.run();callback.run();
                assertNull(slots[2]);assertEquals(15,slots[dest].getAmount());assertTrue(scheduler.timers.isEmpty());
            }
        } finally {f.close();}
    }
}
