package com.bencodez.mcperks.tests.commands;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.*;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;

import org.bukkit.entity.Player;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import com.bencodez.advancedcore.AdvancedCorePlugin;
import com.bencodez.advancedcore.api.command.CommandHandler;
import com.bencodez.mcperks.MCPerksMain;
import com.bencodez.mcperks.commands.CommandLoader;
import com.bencodez.mcperks.perk.Perk;
import com.bencodez.mcperks.userapi.MCPerksUser;

class PerkCommandsTest {
	private final MCPerksMain previous = MCPerksMain.plugin;
	private final MCPerksMain plugin = mock(MCPerksMain.class, RETURNS_DEEP_STUBS);
	private final ArrayList<CommandHandler> commands = new ArrayList<>();
	private final MCPerksUser user = mock(MCPerksUser.class);
	private final Player sender = mock(Player.class);

	@BeforeEach
	void setup() {
		MCPerksMain.plugin = plugin;
	}

	@AfterEach
	void restore() {
		MCPerksMain.plugin = previous;
	}

	private CommandHandler command(String... args) {
		when(plugin.getCommands()).thenReturn(commands);
		try (var core = mockStatic(AdvancedCorePlugin.class)) {
			core.when(AdvancedCorePlugin::getInstance).thenReturn(plugin);
			new CommandLoader(plugin).loadCommands();
		}
		return commands.stream().filter(command -> Arrays.equals(command.getArgs(), args)).findFirst().orElseThrow();
	}

	@Test
	void randomRunsALoadedPerkForTheSender() {
		Perk perk = mock(Perk.class);
		when(perk.getPerk()).thenReturn("Miner");
		when(plugin.getPerkHandler().getLoadedPerks()).thenReturn(new HashMap<>(java.util.Map.of("Miner", perk)));
		when(plugin.getMcperksUserManager().getMCPerksUser(sender)).thenReturn(user);
		command("Random").execute(sender, new String[] { "Random" });
		verify(perk).runPerk(user);
	}

	@Test
	void generalRemovalUsesTheGeneralPermission() {
		CommandHandler removal = command("RemoveActivations", "(player)", "(number)");
		assertEquals("MCPerks.RemoveActivations", removal.getPerm());
	}

	@Test
	void perkRemovalKeepsThePerkSpecificPermission() {
		CommandHandler removal = command("RemovePerkActivations", "(player)", "(Perk)", "(number)");
		assertEquals("MCPerks.RemoveActivations.Perk", removal.getPerm());
	}

	@Test
	void activationLookupReadsThePlayerThenThePerk() {
		when(plugin.getMcperksUserManager().getMCPerksUser("Alex")).thenReturn(user);
		CommandHandler lookup = command("GetPerkActivations", "(player)", "(perk)");
		lookup.execute(sender, new String[] { "GetPerkActivations", "Alex", "Miner" });
		verify(user).getActivations("Miner");
	}

	@ParameterizedTest
	@ValueSource(strings = { "ActivatePerk", "ActivatePerkSilent", "DeactivatePerk" })
	void unknownPerkIsReported(String name) {
		when(plugin.getPerkHandler().getPerk("Missing")).thenReturn(null);
		command(name, "(player)", "(perk)").execute(sender, new String[] { name, "Alex", "Missing" });
		verify(sender).sendMessage("Unknown perk.");
	}
}
