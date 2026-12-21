package com.bencodez.mcperks.tests.live;

import com.bencodez.mcperks.perk.Perk;
import com.bencodez.mcperks.perk.PerkHandler;
import com.bencodez.mcperks.userapi.MCPerksUser;
import org.bukkit.Bukkit;
import org.bukkit.attribute.Attribute;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.InventoryType;

final class ReleaseChecks {
    private final LiveProbe probe;
    private final Player player;
    private final PerkHandler handler;

    ReleaseChecks(LiveProbe probe) {
        this.probe = probe;
        player = probe.player;
        handler = probe.plugin.getPerkHandler();
    }

    void multiplayer() {
        Player second = Bukkit.getPlayerExact("PerkSecond");
        probe.check(second != null && !second.isOp(), "second non-op missing");
        MCPerksUser firstUser = probe.plugin.getMcperksUserManager().getMCPerksUser(player);
        MCPerksUser secondUser = probe.plugin.getMcperksUserManager().getMCPerksUser(second);
        firstUser.setActivations(2);
        firstUser.setActivations("LiveGrant", 1);
        secondUser.setActivations(2);
        probe.definition("LiveGrant").runPerk(firstUser);
        probe.definition("Waiting").runPerk(secondUser);
        probe.definition("LiveGrant").runPerk(secondUser);
        probe.later(20, () -> {
            probe.check(handler.que.size() == 1 && secondUser.getActivations() == 2, "queue reserved a credit");
            probe.check(firstUser.getActivations() == 2 && firstUser.getActivations("LiveGrant") == 0,
                    "wrong specific credit deduction");
            probe.check(player.hasPermission("live.temporary") && !second.hasPermission("live.temporary")
                    && !second.hasPermission("live.waiting"), "first grant leaked or queue ran early");
            Restart.active(probe, "LiveGrant").deactivatePerk(firstUser);
            probe.later(20, () -> {
                probe.check(second.isOnline() && handler.que.isEmpty(), "second player did not dequeue");
                probe.check(secondUser.getActivations() == 1 && firstUser.getActivations() == 2,
                        "wrong credit after dispatch");
                probe.check(!player.hasPermission("live.temporary") && !player.hasPermission("live.waiting")
                        && second.hasPermission("live.waiting"), "wrong recipient after queue dispatch");
                Restart.active(probe, "Waiting").deactivatePerk(secondUser);
                probe.later(10, () -> {
                    probe.check(second.isOnline() && !second.hasPermission("live.waiting")
                            && handler.getActivePerks().isEmpty(), "queued grant survived removal");
                    probe.pass();
                });
            });
        });
    }

    void legacy() {
        Perk classic = probe.definition("Classic");
        Perk modern = probe.definition("LiveGrant");
        probe.check(classic.getTime() == 60 && classic.getCoolDown() == 86400
                && modern.getTime() == classic.getTime() && modern.getCoolDown() == classic.getCoolDown(),
                "numeric and duration formats disagree");
        probe.check(handler.getPerk("Fortune") == null, "default opt-out ignored");
        probe.check(Bukkit.dispatchCommand(Bukkit.getConsoleSender(), "mcp validate Classic"), "validate alias");
        probe.check(Bukkit.dispatchCommand(Bukkit.getConsoleSender(), "perks diagnose PerkTester Classic"),
                "diagnose alias");
        player.addAttachment(probe, "MCPerks.GUI", true);
        player.addAttachment(probe, "MCPerks.Classic", true);
        probe.check(player.performCommand("mcperks"), "GUI command failed");
        probe.later(30, () -> {
            probe.check(player.getOpenInventory().getType() == InventoryType.CHEST, "perk GUI not opened");
            player.closeInventory();
            Perk restored = Restart.active(probe, "Classic");
            probe.check(player.hasPermission("MCPerks.test"), "legacy grant missing");
            probe.getLogger().info("Restored Classic until " + restored.getActiveDeadline());
            restored.deactivatePerk(probe.plugin.getMcperksUserManager().getMCPerksUser(player));
            double base = health();
            probe.activate("HealthA", 60);
            probe.activate("HealthB", 60);
            probe.later(20, () -> stacked(base));
        });
    }

    private double health() {
        return player.getAttribute(Attribute.MAX_HEALTH).getValue();
    }

    private void stacked(double base) {
        probe.check(!player.hasPermission("MCPerks.test"), "legacy permission survived revocation");
        Perk a = Restart.active(probe, "HealthA");
        Perk b = Restart.active(probe, "HealthB");
        probe.check(health() == base + 14 && a.getBossBar() != null && b.getBossBar() != null
                && a.getBossBar() != b.getBossBar(), "expected two independent modifiers and bars");
        probe.plugin.reload();
        probe.later(15, () -> {
            probe.check(health() == base + 14 && handler.getPerk("Fortune") == null, "reload changed grants/defaults");
            MCPerksUser user = probe.plugin.getMcperksUserManager().getMCPerksUser(player);
            a.deactivatePerk(user);
            probe.later(15, () -> {
                probe.check(health() == base + 4 && a.getBossBar() == null && b.getBossBar() != null,
                        "removing one grant disturbed the other");
                b.deactivatePerk(user);
                probe.later(15, () -> {
                    probe.check(health() == base && b.getBossBar() == null, "modifier or bar leaked");
                    probe.pass();
                });
            });
        });
    }
}
