package com.bencodez.mcperks.tests.perk;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import org.junit.jupiter.api.Test;

import com.bencodez.mcperks.configs.ConfigPerks;
import com.bencodez.mcperks.perk.Perk;
import com.bencodez.mcperks.perk.PerkHandler;

class GrantDurationTest {
	@Test
	void customLengthOverridesInfiniteAndInstantDefaultsOnlyForThatGrant() throws Exception {
		try (var config = mockStatic(ConfigPerks.class)) {
			ConfigPerks data = mock(ConfigPerks.class);
			config.when(ConfigPerks::getInstance).thenReturn(data);
			when(data.getPerkDescription(anyString())).thenReturn("");
			for (int original : new int[] { -1, 0, 60 }) {
				when(data.getPerkTimeLasts("Fortune")).thenReturn(original);
				Perk definition = new Perk("Fortune");
				Perk grant = definition.clone();
				applyGrantLength(grant, 86400);
				assertTrue(grant.isTimed());
				assertFalse(grant.isLastForever());
				assertEquals(86400, grant.getTime());
				assertEquals(original, definition.getTime());
				Perk next = definition.clone();
				applyGrantLength(next, original);
				assertEquals(original, next.getTime());
			}
		}
	}

	private static void applyGrantLength(Perk grant, int length) throws Exception {
		var method = PerkHandler.class.getDeclaredMethod("applyGrantLength", Perk.class, int.class);
		method.setAccessible(true);
		method.invoke(null, grant, length);
	}
}
