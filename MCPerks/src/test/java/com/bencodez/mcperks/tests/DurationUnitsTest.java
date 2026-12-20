package com.bencodez.mcperks.tests;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import org.junit.jupiter.api.Test;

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
		Perk grant = mock(Perk.class);
		var effects = new java.util.ArrayList<>(java.util.List.of(Effect.Fortune, Effect.Commands,
				Effect.GlobalCommands, Effect.Rewards));
		when(grant.getEffects()).thenReturn(effects);
		when(grant.getTime()).thenReturn(-1);
		assertEquals(0, method.invoke(null, grant, 1000L, 1000L));
		verify(grant, never()).setTime(anyInt());
		assertEquals(5, method.invoke(null, grant, 5500L, 1000L));
		verify(grant).setTime(5);
		verify(grant).setEffects(new java.util.ArrayList<>(java.util.List.of(Effect.Fortune)));
		assertEquals(4, effects.size());
	}
}
