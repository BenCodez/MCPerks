package com.bencodez.mcperks.tests;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import org.junit.jupiter.api.Test;

import com.bencodez.mcperks.perk.*;
import com.bencodez.mcperks.configs.*;

class DefaultReloadTest {
	@Test
	void optOutSurvivesReload() throws Exception {
		var plugin = mock(com.bencodez.mcperks.MCPerksMain.class, RETURNS_DEEP_STUBS);
		var handler = mock(PerkHandler.class);
		var field = PerkHandler.class.getDeclaredField("plugin");
		field.setAccessible(true);
		field.set(handler, plugin);
		field = PerkHandler.class.getDeclaredField("loadedPerks");
		field.setAccessible(true);
		field.set(handler, new java.util.HashMap<>());
		doCallRealMethod().when(handler).reload();
		when(plugin.getConfigFile().getLoadDefaultPerks()).thenReturn(false, true);
		handler.reload();
		verify(handler, never()).copyPerks();
		handler.reload();
		verify(handler).copyPerks();
		verify(handler, times(2)).loadEnabledPerks(false);
	}
}
