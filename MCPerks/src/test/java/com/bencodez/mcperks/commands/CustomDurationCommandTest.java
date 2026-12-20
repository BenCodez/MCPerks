package com.bencodez.mcperks.commands;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import org.bukkit.command.CommandSender;
import org.junit.jupiter.api.Test;

import com.bencodez.mcperks.MCPerksMain;
import com.bencodez.mcperks.perk.Perk;

class CustomDurationCommandTest {
	@Test
	void bothCommandsForwardCustomAndLegacyDurationsAndRejectInvalidValues() {
		MCPerksMain plugin = mock(MCPerksMain.class, RETURNS_DEEP_STUBS);
		Perk perk = mock(Perk.class);
		when(plugin.getPerkHandler().getPerk("Fortune")).thenReturn(perk);
		CommandLoader loader = new CommandLoader(plugin);
		loader.loadTabComplete();
		CommandSender sender = mock(CommandSender.class);
		var full = loader.durationCommand(null);
		var shortcut = loader.durationCommand("Fortune");
		assertTrue(full.argsMatch("2h17m", 3));
		assertTrue(shortcut.argsMatch("90", 2));
		full.execute(sender, new String[] { "ActivatePerk", "Ben", "Fortune", "2h17m" });
		shortcut.execute(sender, new String[] { "Fortune", "Ben", "24h" });
		shortcut.execute(sender, new String[] { "Fortune", "Ben", "90" });
		verify(perk).forcePerk("Ben", 8220);
		verify(perk).forcePerk("Ben", 86400);
		verify(perk).forcePerk("Ben", 90);
		for (String invalid : new String[] { "0", "-1", "24hx", "9999999999h" }) {
			full.execute(sender, new String[] { "ActivatePerk", "Ben", "Fortune", invalid });
		}
		verify(perk, times(3)).forcePerk(anyString(), anyInt());
		verify(perk, never()).forcePerk(anyString());
	}
}
