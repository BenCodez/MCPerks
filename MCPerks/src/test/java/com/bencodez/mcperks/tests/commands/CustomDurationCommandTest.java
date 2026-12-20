package com.bencodez.mcperks.tests.commands;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import org.bukkit.command.CommandSender;
import org.junit.jupiter.api.Test;

import com.bencodez.advancedcore.api.command.CommandHandler;
import com.bencodez.mcperks.commands.CommandLoader;
import com.bencodez.mcperks.MCPerksMain;
import com.bencodez.mcperks.perk.Perk;

class CustomDurationCommandTest {
	@Test
	void bothCommandsForwardCustomAndLegacyDurationsAndRejectInvalidValues() throws Exception {
		MCPerksMain plugin = mock(MCPerksMain.class, RETURNS_DEEP_STUBS);
		Perk perk = mock(Perk.class);
		when(plugin.getPerkHandler().getPerk("Fortune")).thenReturn(perk);
		CommandLoader loader = new CommandLoader(plugin);
		loader.loadTabComplete();
		CommandSender sender = mock(CommandSender.class);
		var full = durationCommand(loader, null);
		var shortcut = durationCommand(loader, "Fortune");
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

	private static CommandHandler durationCommand(CommandLoader loader, String shortcut) throws Exception {
		var method = CommandLoader.class.getDeclaredMethod("durationCommand", String.class);
		method.setAccessible(true);
		return (CommandHandler) method.invoke(loader, shortcut);
	}
}
