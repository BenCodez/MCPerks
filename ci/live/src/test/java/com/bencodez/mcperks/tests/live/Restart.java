package com.bencodez.mcperks.tests.live;

import com.bencodez.mcperks.perk.Perk;
import com.bencodez.mcperks.perk.PerkHandler;
import com.bencodez.mcperks.userapi.MCPerksUser;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import org.bukkit.entity.Player;

final class Restart {
    private static final Path DEADLINE = Path.of("expected-deadline");

    static Perk active(LiveProbe probe, String name) {
        List<Perk> found = probe.plugin.getPerkHandler().getActivePerks().stream()
                .filter(grant -> grant.getPerk().equals(name)).toList();
        probe.check(found.size() == 1, name + " grants: " + found.size());
        return found.get(0);
    }

    static void run(LiveProbe probe) {
        PerkHandler handler = probe.plugin.getPerkHandler();
        Player player = probe.player;
        MCPerksUser user = probe.plugin.getMcperksUserManager().getMCPerksUser(player);
        if (probe.scenario.equals("seed")) {
            probe.check(probe.plugin.getConfigFile().getLimitActivations(), "credit fixture not loaded");
            user.setActivations(3);
            user.setActivations("LiveGrant", 2);
            probe.definition("LiveGrant").runPerkPerk(user, false);
            probe.definition("Waiting").runPerkPerk(user, false);
            probe.check(handler.que.size() == 1, "second request did not queue");
            probe.activate("Always", -1);
        } else {
            probe.check(handler.que.isEmpty(), "pending request survived shutdown");
        }
        probe.later(30, () -> {
            long cooldown = user.getPerkCoolDown(probe.definition("LiveGrant"));
            probe.check(cooldown > System.currentTimeMillis(), "activation cooldown lost");
            try {
                Path saved = Path.of("expected-cooldown");
                if (probe.scenario.equals("seed")) Files.writeString(saved, Long.toString(cooldown));
                else probe.check(cooldown == Long.parseLong(Files.readString(saved)), "cooldown changed on restart");
            } catch (java.io.IOException error) {
                throw new AssertionError(error);
            }
            probe.check(user.getActivations() == 3, "queued or restored grant spent global credit");
            probe.check(user.getActivations("LiveGrant") == 1, "expected exactly one perk credit spent");
            probe.check(!player.hasPermission("live.waiting"), "queued perk ran unexpectedly");
            if (probe.scenario.equals("verify")) {
                probe.check(handler.getActivePerks().isEmpty(), "revoked grants returned");
                probe.check(!player.hasPermission("live.temporary") && !player.hasPermission("live.permanent"),
                        "permissions returned after revocation");
                probe.pass();
                return;
            }
            Perk timed = active(probe, "LiveGrant");
            Perk permanent = active(probe, "Always");
            probe.check(permanent.isLastForever(), "permanent grant gained an expiry");
            probe.check(player.hasPermission("live.temporary") && player.hasPermission("live.permanent"),
                    "active permissions missing");
            long deadline = timed.getActiveDeadline();
            probe.check(deadline > System.currentTimeMillis(), "grant already expired");
            try {
                if (probe.scenario.equals("seed")) {
                    Files.writeString(DEADLINE, Long.toString(deadline));
                    probe.pass();
                    return;
                }
                probe.check(deadline == Long.parseLong(Files.readString(DEADLINE)), "deadline changed on restore");
            } catch (java.io.IOException error) {
                throw new AssertionError(error);
            }
            timed.deactivatePerk(user);
            permanent.deactivatePerk(user);
            probe.later(20, () -> {
                probe.check(!player.hasPermission("live.temporary") && !player.hasPermission("live.permanent"),
                        "revoked permissions retained");
                probe.pass();
            });
        });
    }
}
