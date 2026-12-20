package com.bencodez.mcperks.tests.commands;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CopyOnWriteArrayList;

import org.bukkit.Material;
import org.bukkit.Server;
import org.bukkit.World;
import org.bukkit.command.CommandSender;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import com.bencodez.mcperks.scheduling.OwnerTasks;
import com.bencodez.mcperks.tests.scheduling.OwnerTaskHarness;
import org.junit.jupiter.api.Test;

import com.bencodez.mcperks.MCPerksMain;
import com.bencodez.mcperks.commands.PerkDiagnostics;
import com.bencodez.mcperks.perk.Effect;
import com.bencodez.mcperks.perk.EffectHandler;
import com.bencodez.mcperks.perk.Perk;
import com.bencodez.mcperks.perk.PerkHandler;
import com.bencodez.mcperks.perk.PerkSystemType;

class PerkDiagnosticsTest {
	private static final String PERMISSION = "MCPerks.Admin.Diagnose";
	private static final UUID PLAYER_ID = UUID.fromString("f311eae5-5103-4a5a-9f88-fecde85b79f8");

	private final MCPerksMain plugin = mock(MCPerksMain.class);
	private final Server server = mock(Server.class);
	private final CommandSender sender = mock(CommandSender.class);
	private final Player player = mock(Player.class);
	private final World world = mock(World.class);
	private final PerkHandler handler = mock(PerkHandler.class);
	private final List<String> output = new ArrayList<>();
	private final CopyOnWriteArrayList<Perk> grants = new CopyOnWriteArrayList<>();
	private final PerkDiagnostics command = new PerkDiagnostics(plugin);

	private OwnerTaskHarness scheduler;

	@AfterEach
	void retire() {
		OwnerTasks.shutdown(plugin);
	}

	@BeforeEach
	void setUp() {
		when(sender.hasPermission(PERMISSION)).thenReturn(true);
		doAnswer(call -> {
			output.add(call.getArgument(0));
			return null;
		}).when(sender).sendMessage(anyString());
		when(plugin.getServer()).thenReturn(server);
		when(plugin.getPerkHandler()).thenReturn(handler);
		when(server.getPlayerExact("Alex")).thenReturn(player);
		when(player.isOnline()).thenReturn(true);
		when(player.getName()).thenReturn("Alex");
		when(player.getUniqueId()).thenReturn(PLAYER_ID);
		when(player.getWorld()).thenReturn(world);
		when(world.getName()).thenReturn("regular");
		when(handler.getActivePerks()).thenReturn(grants);
		when(plugin.isEnabled()).thenReturn(true);
		scheduler = new OwnerTaskHarness(plugin, player, true);
		org.mockito.Mockito.clearInvocations(plugin, server, player);
	}

	@Test
	void checksTheSameSessionOnThePlayerOwnerBeforeInspecting() {
		assertTrue(command.onCommand(sender, null, "mcperks", new String[] {"Alex"}));
		verify(player, never()).getWorld();
		verify(player, never()).hasPermission(anyString());
		verifyNoInteractions(handler);
		when(server.getPlayerExact("Alex")).thenReturn(mock(Player.class));
		scheduler.tasks.remove().run();
		assertTrue(has("Player must be online"));
		verifyNoInteractions(handler);
	}

	@Test
	void playerReplyRechecksPermissionOnTheSendersOwner() {
		Player admin = mock(Player.class);
		scheduler.registerOwner(admin);
		when(admin.isValid()).thenReturn(true);
		when(admin.isOnline()).thenReturn(true);
		UUID id = UUID.randomUUID();
		when(admin.getUniqueId()).thenReturn(id);
		when(server.getPlayer(id)).thenReturn(admin);
		when(admin.hasPermission(PERMISSION)).thenReturn(true);
		assertTrue(command.onCommand(admin, null, "mcperks", new String[] {"Alex"}));
		scheduler.tasks.remove().run();
		verify(admin, never()).sendMessage(anyString());
		when(admin.hasPermission(PERMISSION)).thenReturn(false);
		scheduler.tasks.remove().run();
		verify(admin, org.mockito.Mockito.times(2)).hasPermission(PERMISSION);
		verify(admin, never()).sendMessage(anyString());
	}

	@Test
	void registeredFormsKeepExactPlayerNamesAndCheckPermissionFirst() {
		var commands = new ArrayList<com.bencodez.advancedcore.api.command.CommandHandler>();
		when(plugin.getCommands()).thenReturn(commands);
		when(plugin.getOptions()).thenReturn(mock(com.bencodez.advancedcore.AdvancedCoreConfigOptions.class));
		PerkDiagnostics.register(plugin);
		org.junit.jupiter.api.Assertions.assertEquals(2, commands.size());
		var summary = commands.get(0);
		var detail = commands.get(1);
		org.junit.jupiter.api.Assertions.assertArrayEquals(new String[] {"Diagnose", "(player)"}, summary.getArgs());
		org.junit.jupiter.api.Assertions.assertArrayEquals(new String[] {"Diagnose", "(player)", "(perk)"}, detail.getArgs());
		for (var handler : commands) {
			org.junit.jupiter.api.Assertions.assertEquals(PERMISSION, handler.getPerm());
			assertFalse(handler.runCommand(sender, new String[] {"diagnose"}));
			assertFalse(handler.runCommand(sender, new String[] {"validate", "Alex"}));
			assertFalse(handler.runCommand(sender, new String[] {"diagnose", "Alex", "Miner", "extra"}));
		}
		when(sender.hasPermission(PERMISSION)).thenReturn(false);
		assertTrue(detail.runCommand(sender, new String[] {"diagnose", "Alex", "Miner"}));
		verifyNoInteractions(server, player, handler);
		when(sender.hasPermission(PERMISSION)).thenReturn(true);
		assertTrue(summary.runCommand(sender, new String[] {"DIAGNOSE", "Al"}));
		assertTrue(has("Player must be online"));
		verify(server).getPlayerExact("Al");
		when(handler.getUnloadedPerks()).thenReturn(Map.of("Broken", "invalid configuration"));
		assertTrue(detail.runCommand(sender, new String[] {"diagnose", "Alex", "Broken"}));
		while (!scheduler.tasks.isEmpty()) scheduler.tasks.remove().run();
		assertTrue(has("Broken"));
	}

	@Test
	void deniesBeforeLookingUpTheTarget() {
		when(sender.hasPermission(PERMISSION)).thenReturn(false);
		run("Alex", "Miner");
		assertTrue(has("Permission denied"));
		verifyNoInteractions(plugin, server, handler, player);
	}

	@Test
	void requiresAnExactOnlineSession() {
		when(player.isOnline()).thenReturn(false);
		run("Alex", "Miner");
		assertTrue(has("Player must be online"));
		verifyNoInteractions(handler);

		output.clear();
		run("Al", "Miner");
		assertTrue(has("Player must be online"));
		verifyNoInteractions(handler);
	}

	@Test
	void listsConfiguredFailuresAndActualGrantExpiry() {
		when(handler.getUnloadedPerks()).thenReturn(Map.of("Broken", "invalid configuration or load failure"));
		grants.add(grant(42));
		grants.add(grant(-1));
		run("Alex");
		assertTrue(has("Broken=invalid configuration"));
		assertTrue(has("expiry passed 1970-01-01T00:00:00.042Z"));
		assertTrue(has("no expiry"));
	}

	@Test
	void reportsCurrentDefinitionAndRetainedGrantWithoutPredictingAnEvent() {
		Perk definition = perk("Miner");
		when(handler.getLoadedPerks()).thenReturn(Map.of("Miner", definition));
		definition.getEffects().add(Effect.IncreaseMiningArea);
		when(definition.getWhitelistedTools()).thenReturn(new ArrayList<>(List.of(Material.WOODEN_PICKAXE)));
		Perk retained = grant(Long.MAX_VALUE);
		when(retained.getDisabledWorlds()).thenReturn(new ArrayList<>(List.of("restricted")));
		when(retained.isNotInDisabledWorld("regular")).thenReturn(true);
		retained.getEffects().add(Effect.IncreaseMiningArea);
		when(retained.getRequiredEnchants()).thenReturn(new HashMap<>(Map.of("FORTUNE", 2)));
		when(retained.getWhitelistedTools()).thenReturn(new ArrayList<>(List.of(Material.IRON_PICKAXE)));
		when(retained.getWhitelistedBlocks()).thenReturn(new ArrayList<>(List.of(Material.STONE)));
		when(retained.getBlacklistedBlocks()).thenReturn(new ArrayList<>(List.of(Material.BEDROCK)));
		grants.add(retained);
		when(handler.effectActive(Effect.Fortune, PLAYER_ID.toString(), "regular")).thenReturn(true);

		run("Alex", "miner");
		assertTrue(has("Missing self-activation permission"));
		assertTrue(has("expires "));
		assertTrue(has("player in recipient list"));
		assertTrue(has("FORTUNE=2"));
		assertTrue(has("Configured definition mining, tree harvest, and auto-plant restrictions | Tools: [WOODEN_PICKAXE]"));
		assertTrue(has("Active grant mining, tree harvest, and auto-plant restrictions | Tools: [IRON_PICKAXE]"));
		assertTrue(has("Allowed blocks: [STONE]"));
		assertTrue(has("Denied blocks: [BEDROCK]"));
		assertTrue(has("check (any grant): true"));

		output.clear();
		when(world.getName()).thenReturn("restricted");
		run("Alex", "Miner");
		assertTrue(has("current world disabled"));
		assertTrue(has("check (any grant): false"));
		verify(handler).effectActive(Effect.Fortune, PLAYER_ID.toString(), "restricted");
		verify(handler).effectActive(Effect.IncreaseMiningArea, PLAYER_ID.toString(), "restricted");
	}

	@Test
	void readsReloadedDefinitionsAndRemovedGrantsOnTheNextCommand() {
		Perk definition = perk("Miner");
		when(handler.getLoadedPerks()).thenReturn(Map.of("Miner", definition));
		grants.add(grant(-1));
		run("Alex", "Miner");
		assertTrue(has("configuration: loaded"));
		assertTrue(has("no expiry"));

		output.clear();
		grants.clear();
		when(handler.getLoadedPerks()).thenReturn(Map.of());
		when(handler.getUnloadedPerks()).thenReturn(Map.of("Miner", "disabled configuration"));
		run("Alex", "Miner");
		assertTrue(has("disabled configuration"));
		assertTrue(has("No active grant"));
		assertFalse(has("no expiry"));
	}

	@Test
	void preservesExactCaseAndRejectsAmbiguousAliases() {
		Perk upper = perk("Miner");
		when(handler.getLoadedPerks()).thenReturn(Map.of("Miner", upper));
		when(handler.getUnloadedPerks()).thenReturn(Map.of("miner", "invalid YAML"));

		run("Alex", "miner");
		assertTrue(has("miner configuration: invalid YAML"));
		assertFalse(has("Configured definition effects"));

		output.clear();
		run("Alex", "Miner");
		assertTrue(has("Miner configuration: loaded"));

		output.clear();
		run("Alex", "MINER");
		assertTrue(has("Enter an exact perk name"));
	}

	@Test
	void describesConfiguredAndRetainedPermissionsSeparatelyFromRecordedRecipients() {
		Perk definition = perk("Miner");
		PerkSystemType scope = PerkSystemType.PERMISSION;
		when(definition.getAudiencePermission()).thenReturn("example.audience");
		when(definition.getPerkType()).thenReturn(scope);
		when(handler.getLoadedPerks()).thenReturn(Map.of("Miner", definition));
		grants.add(grant(-1));

		run("Alex", "Miner");
		assertTrue(has("Missing PERMISSION-scope permission: example.audience"));
		assertTrue(has("player in recipient list"));

		output.clear();
		when(definition.getPerkType()).thenReturn(PerkSystemType.PLAYER);
		Perk retained = grants.getFirst();
		when(retained.getPerkType()).thenReturn(scope);
		when(retained.getAudiencePermission()).thenReturn("example.retained");
		run("Alex", "Miner");
		assertTrue(has("Missing PERMISSION-scope permission: example.retained"));

		output.clear();
		when(handler.getLoadedPerks()).thenReturn(Map.of());
		run("Alex", "Miner");
		assertTrue(has("Missing PERMISSION-scope permission: example.retained"));
	}

	@Test
	void appliesTheFlyWorldChangeListenersSelectedGrantPolicy() {
		Perk definition = perk("Flight");
		when(definition.getEffects()).thenReturn(new ArrayList<>(List.of(Effect.Fly)));
		when(handler.getLoadedPerks()).thenReturn(Map.of("Flight", definition));
		Perk active = grant(-1);
		when(active.getPerk()).thenReturn("Flight");
		when(active.getEffects()).thenReturn(new ArrayList<>(List.of(Effect.Fly)));
		when(active.getFlyWorlds()).thenReturn(new ArrayList<>(List.of("flight_world")));
		grants.add(active);
		when(handler.effectActive(Effect.Fly, PLAYER_ID.toString(), "regular")).thenReturn(true);
		EffectHandler effects = mock(EffectHandler.class);
		when(plugin.getEffectHandler()).thenReturn(effects);
		when(effects.getFlyWorlds(PLAYER_ID.toString())).thenReturn(new ArrayList<>(List.of("flight_world")));

		run("Alex", "Flight");
		assertTrue(has("check (any grant): true"));
		assertTrue(has("Fly world-change listener rejects this world"));
	}

	@Test
	void reportsMalformedWorldListsWithoutEvaluatingBrokenRuntimePredicate() throws Exception {
		YamlConfiguration data = new YamlConfiguration();
		data.loadFromString("DisabledWorlds: [null, 42, restricted]");
		Perk malformed = grant(-1);
		Field disabledWorlds = Perk.class.getDeclaredField("disabledWorlds");
		disabledWorlds.setAccessible(true);
		disabledWorlds.set(malformed, new ArrayList<>(data.getList("DisabledWorlds")));
		when(malformed.getDisabledWorlds()).thenCallRealMethod();
		when(handler.getLoadedPerks()).thenReturn(Map.of("Miner", malformed));
		grants.add(malformed);

		run("Alex", "Miner");

		assertTrue(has("[null, 42, restricted] (invalid configuration: expected world names)"));
		assertTrue(has("listener recipient/world check unavailable due to invalid DisabledWorlds"));
		verify(malformed, never()).isNotInDisabledWorld(anyString());
		verify(handler, never()).effectActive(Effect.Fortune, PLAYER_ID.toString(), "regular");
	}

	@Test
	void identifiesInvalidOverrideSeparatelyFromEffectiveWorlds() {
		Perk definition = perk("Miner");
		when(definition.isInvalidDisabledWorldsOverride()).thenReturn(true);
		when(definition.getDisabledWorlds()).thenReturn(List.of("default_world"));
		when(handler.getLoadedPerks()).thenReturn(Map.of("Miner", definition));

		run("Alex", "Miner");

		assertTrue(has("invalid DisabledWorlds override: expected a list. Using global defaults."));
		assertTrue(has("Disabled worlds: [default_world]"));
	}

	private Perk perk(String name) {
		Perk perk = mock(Perk.class);
		when(perk.getPerk()).thenReturn(name);
		when(perk.getPerkType()).thenReturn(PerkSystemType.PLAYER);
		ArrayList<Effect> effects = new ArrayList<>(List.of(Effect.Fortune));
		when(perk.getEffects()).thenReturn(effects);
		when(perk.hasEffect(org.mockito.ArgumentMatchers.any(Effect.class)))
				.thenAnswer(call -> perk.getEffects().contains(call.getArgument(0)));
		when(perk.isNotInDisabledWorld("regular")).thenReturn(true);
		return perk;
	}

	private Perk grant(long expiry) {
		Perk perk = perk("Miner");
		when(perk.getScheduledExpiry()).thenReturn(expiry);
		when(perk.getEffectedPlayers()).thenReturn(new ArrayList<>(List.of(PLAYER_ID.toString())));
		return perk;
	}

	private void run(String... args) {
		assertTrue(command.onCommand(sender, null, "mcperks", args));
		while (!scheduler.tasks.isEmpty()) scheduler.tasks.remove().run();
	}

	private boolean has(String fragment) {
		return output.stream().anyMatch(line -> line.contains(fragment));
	}
}
