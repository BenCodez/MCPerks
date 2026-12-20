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
}
