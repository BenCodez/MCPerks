package com.bencodez.mcperks.perk;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import org.junit.jupiter.api.Test;

import com.bencodez.mcperks.configs.ConfigPerks;

class GrantDurationTest {
	@Test
	void customLengthOverridesInfiniteAndInstantDefaultsOnlyForThatGrant() {
		try (var config = mockStatic(ConfigPerks.class)) {
			ConfigPerks data = mock(ConfigPerks.class);
			config.when(ConfigPerks::getInstance).thenReturn(data);
			when(data.getPerkDescription(anyString())).thenReturn("");
			for (int original : new int[] { -1, 0, 60 }) {
				when(data.getPerkTimeLasts("Fortune")).thenReturn(original);
				Perk definition = new Perk("Fortune");
				Perk grant = definition.clone();
				PerkHandler.applyGrantLength(grant, 86400);
				assertTrue(grant.isTimed());
				assertFalse(grant.isLastForever());
				assertEquals(86400, grant.getTime());
				assertEquals(original, definition.getTime());
				Perk next = definition.clone();
				PerkHandler.applyGrantLength(next, original);
				assertEquals(original, next.getTime());
			}
		}
	}
}
