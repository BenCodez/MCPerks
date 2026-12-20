package com.bencodez.mcperks.tests;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import org.junit.jupiter.api.Test;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import com.bencodez.mcperks.MCPerksMain;
import com.bencodez.advancedcore.api.misc.MiscUtils;

import com.bencodez.mcperks.perk.*;
import com.bencodez.mcperks.configs.*;

class DurationUnitsTest {
	@Test
	void keepsNumericSettingsInTheirOriginalUnits() {
		assertEquals(15, PerkDuration.hideTicks(15));
		assertEquals(300, PerkDuration.hideTicks("15s"));
		assertEquals(-1, PerkDuration.hideTicks(null));
		assertEquals(1000, PerkDuration.repairMillis("1000"));
		assertEquals(1000, PerkDuration.repairMillis("1s"));
		assertEquals(250, PerkDuration.repairMillis("250ms"));
		assertEquals(5400, PerkDuration.seconds("1h30m"));
		assertThrows(IllegalArgumentException.class, () -> PerkDuration.repairMillis("0s"));
		assertThrows(ArithmeticException.class, () -> PerkDuration.hideTicks("2000d"));
		assertEquals("30s", PerkDuration.display(30000));
	}

	@Test
	void restartUsesTheStoredDeadlineEvenForCustomDurations() {
		long now = 1700000000000L;
		assertEquals(0, PerkDuration.remainingSeconds(0, now));
		assertEquals(0, PerkDuration.remainingSeconds(-2, now));
		assertEquals(0, PerkDuration.remainingSeconds(now - 1, now));
		assertEquals(0, PerkDuration.remainingSeconds(now, now));
		assertEquals(1, PerkDuration.remainingSeconds(now + 1, now));
		assertEquals(2, PerkDuration.remainingSeconds(now + 1001, now));
		assertEquals(86400, PerkDuration.remainingSeconds(now + 86400000L, now));
		assertEquals(-1, PerkDuration.remainingSeconds(-1, now));
	}

	@Test
	void restartOverridesInfiniteDefaultsAndDoesNotRepeatRewards() throws Exception {
		var method = PerkHandler.class.getDeclaredMethod("resumeGrant", Perk.class, long.class, long.class);
		method.setAccessible(true);
		var next = Perk.class.getDeclaredMethod("nextActivationEffects");
		next.setAccessible(true);
		Perk grant = mock(Perk.class, CALLS_REAL_METHODS);
		var effects = new java.util.ArrayList<>(java.util.List.of(Effect.Fortune, Effect.Commands,
				Effect.GlobalCommands, Effect.Rewards, Effect.Commands, Effect.HealAll, Effect.CureHunger,
				Effect.CureSpells));
		grant.setEffects(effects);
		grant.setTime(-1);
		doReturn(new java.util.ArrayList<String>()).when(grant).getDisableCommands();
		assertEquals(0, method.invoke(null, grant, 1000L, 1000L));
		assertEquals(-1, grant.getTime());
		assertEquals(5, method.invoke(null, grant, 5500L, 1000L));
		assertEquals(5, grant.getTime());
		assertEquals(java.util.List.of(Effect.Fortune), next.invoke(grant));
		assertSame(effects, grant.getEffects(), "joins still see the configured effects");
		assertSame(effects, next.invoke(grant), "timer reactivation uses the full list");
		assertEquals(8, effects.size());

		doReturn(new java.util.ArrayList<>(java.util.List.of("ability off"))).when(grant).getDisableCommands();
		assertEquals(5, method.invoke(null, grant, 5500L, 1000L));
		assertEquals(java.util.List.of(Effect.Fortune, Effect.Commands, Effect.Commands), next.invoke(grant));
		assertSame(effects, next.invoke(grant));
		assertEquals(8, effects.size());
	}

	@Test
	void offlinePairedCommandsResumeOnceAfterPermissionCheck() throws Exception {
		MCPerksMain previous = MCPerksMain.plugin;
		try (var config = mockStatic(ConfigPerks.class); var bukkit = mockStatic(Bukkit.class);
				var utils = mockStatic(MiscUtils.class)) {
			MCPerksMain.plugin = mock(MCPerksMain.class, RETURNS_DEEP_STUBS);
			ConfigPerks data = mock(ConfigPerks.class);
			config.when(ConfigPerks::getInstance).thenReturn(data);
			when(data.getPerkDescription(anyString())).thenReturn("");
			when(data.getPerkEffects("paired")).thenReturn(new java.util.ArrayList<>(java.util.List.of("Commands")));
			when(data.getDisableCommands("paired")).thenReturn(new java.util.ArrayList<>(java.util.List.of("ability off")));
			Player player = mock(Player.class);
			var id = java.util.UUID.randomUUID();
			when(player.getUniqueId()).thenReturn(id);
			MiscUtils misc = mock(MiscUtils.class);
			utils.when(MiscUtils::getInstance).thenReturn(misc);
			Perk grant = new Perk("paired");
			var type = Perk.class.getDeclaredField("perkType");
			type.setAccessible(true);
			type.set(grant, PerkSystemType.PERMISSION);
			grant.setActive(true);
			grant.getEffectedPlayers().add(id.toString());
			var defer = Perk.class.getDeclaredMethod("deferOfflineCommands");
			defer.setAccessible(true);
			defer.invoke(grant);
			bukkit.when(() -> Bukkit.getPlayer(id)).thenReturn(player);
			grant.resumePairedCommands(player, false);
			verifyNoInteractions(misc);
			grant.resumePairedCommands(player, true);
			grant.resumePairedCommands(player, true);
			verify(misc).executeConsoleCommands(eq(player), eq(grant.getCommands()), any(), eq(false));
		} finally {
			MCPerksMain.plugin = previous;
		}
	}
}
