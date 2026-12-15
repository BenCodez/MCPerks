package com.bencodez.mcperks.tests.listeners;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicInteger;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.junit.jupiter.api.Test;
import com.bencodez.mcperks.MCPerksMain;
import com.bencodez.mcperks.perk.PerkHandler;
import com.bencodez.mcperks.scheduling.OwnerTasks;
import com.bencodez.mcperks.tests.scheduling.OwnerTaskHarness;

class RefillLifecycleTest {
    @Test void productionListenerStartupInitializesAndUnloadRetiresSchedulerAdmission() throws Exception {
        MCPerksMain plugin=mock(MCPerksMain.class,CALLS_REAL_METHODS); when(plugin.isEnabled()).thenReturn(true);
        Player player=mock(Player.class); var scheduler=new OwnerTaskHarness(plugin,player);
        OwnerTasks.shutdown(plugin); // remove the fixture's admission so only production can reopen it
        var handler=mock(PerkHandler.class); when(plugin.getPerkHandler()).thenReturn(handler);
        when(handler.getActivePerks()).thenReturn(new CopyOnWriteArrayList<>());
        var previous=MCPerksMain.plugin; MCPerksMain.plugin=plugin;
        try (var bukkit=mockStatic(Bukkit.class,CALLS_REAL_METHODS)) {
            bukkit.when(Bukkit::getPluginManager).thenReturn(scheduler.lifecycle.manager);
            plugin.loadListeners();
            var runs=new AtomicInteger();var retired=new AtomicInteger();
            OwnerTasks.later(plugin,player,runs::incrementAndGet,retired::incrementAndGet,1);
            assertEquals(1,scheduler.timers.size(),"production startup admits an owner task");
            plugin.onUnLoad();scheduler.timers.remove().run();
            assertEquals(0,runs.get());assertEquals(1,retired.get());
        } finally { OwnerTasks.shutdown(plugin); MCPerksMain.plugin=previous; }
    }
}
