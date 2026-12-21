package com.bencodez.mcperks.tests.live;

import com.bencodez.mcperks.MCPerksMain;
import com.bencodez.mcperks.perk.Perk;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;

public final class LiveProbe extends JavaPlugin {
    MCPerksMain plugin;
    Player player;
    String scenario;

    @Override public void onEnable() {
        plugin = (MCPerksMain) Bukkit.getPluginManager().getPlugin("MCPerks");
        scenario = System.getProperty("live.scenario");
        later(10, this::awaitLogin);
    }

    private void awaitLogin() {
        player = Bukkit.getPlayerExact("PerkTester");
        if (player == null || ("multiplayer".equals(scenario) && Bukkit.getPlayerExact("PerkSecond") == null)) {
            later(10, this::awaitLogin);
            return;
        }
        later(10, () -> awaitData(60));
    }

    private void awaitData(int retries) {
        // An online player can precede publication of AdvancedCore's user cache.
        // Only poll the read, never replay a partially completed activation.
        try {
            plugin.getMcperksUserManager().getMCPerksUser(player).isIgnorePerkEffects();
            if ("multiplayer".equals(scenario)) {
                plugin.getMcperksUserManager().getMCPerksUser(Bukkit.getPlayerExact("PerkSecond")).isIgnorePerkEffects();
            }
        } catch (IllegalStateException pending) {
            if (retries == 0 || pending.getMessage() == null
                    || !pending.getMessage().startsWith("Shared user data is still loading")) throw pending;
            later(10, () -> awaitData(retries - 1));
            return;
        }
        check(!player.isOp(), "probe must be non-op");
        switch (scenario) {
            case "multiplayer" -> new ReleaseChecks(this).multiplayer();
            case "legacy" -> new ReleaseChecks(this).legacy();
            case "smoke" -> smoke();
            case "protection" -> new Protection(this).start();
            case "seed", "recover", "verify" -> Restart.run(this);
            default -> throw new AssertionError("unknown scenario " + scenario);
        }
    }

    void later(long ticks, Runnable test) {
        Bukkit.getScheduler().runTaskLater(this, () -> {
            try {
                check(plugin.isEnabled(), "MCPerks disabled");
                check(player == null || player.isOnline(), "test player left");
                test.run();
            } catch (Throwable error) {
                getLogger().log(java.util.logging.Level.SEVERE, "PROBE_FAILED", error);
            }
        }, ticks);
    }

    void check(boolean ok, String reason) {
        if (!ok) throw new AssertionError(reason);
    }

    Perk definition(String name) {
        Perk perk = plugin.getPerkHandler().getPerk(name);
        check(perk != null, "missing perk " + name);
        return perk;
    }

    void activate(String name, int seconds) {
        definition(name).activatePerk(plugin.getMcperksUserManager().getMCPerksUser(player), seconds);
    }

    private void smoke() {
        check(!player.hasPermission("live.temporary"), "permission leaked before grant");
        activate("LiveGrant", 5);
        later(20, () -> {
            check(player.hasPermission("live.temporary"), "grant did not apply");
            plugin.reload();
            definition("LiveGrant");
            check(player.hasPermission("live.temporary"), "reload lost active grant");
            later(120, () -> {
                check(!player.hasPermission("live.temporary"), "expired permission retained");
                check(plugin.getPerkHandler().getActivePerks().isEmpty(), "expired grant retained");
                pass();
            });
        });
    }

    void pass() {
        getLogger().info("PROBE_PASSED " + scenario);
    }
}
