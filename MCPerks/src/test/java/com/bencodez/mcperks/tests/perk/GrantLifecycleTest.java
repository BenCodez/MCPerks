package com.bencodez.mcperks.tests.perk;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.UUID;

import org.bukkit.Bukkit;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.scheduler.BukkitScheduler;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.bencodez.mcperks.MCPerksMain;
import com.bencodez.mcperks.configs.ConfigPerks;
import com.bencodez.mcperks.data.ServerData;
import com.bencodez.mcperks.perk.Effect;
import com.bencodez.mcperks.perk.Perk;
import com.bencodez.mcperks.perk.PerkHandler;
import com.bencodez.mcperks.perk.PerkSystemType;
import com.bencodez.mcperks.scheduling.OwnerTasks;
import com.bencodez.mcperks.userapi.MCPerksUser;

class GrantLifecycleTest {
	private final MCPerksMain previous = MCPerksMain.plugin;
	private final MCPerksMain main = mock(MCPerksMain.class, RETURNS_DEEP_STUBS);
	private final MCPerksUser user = mock(MCPerksUser.class);
	private final YamlConfiguration data = new YamlConfiguration();
	private final ServerData server = spy(new ServerData(main));
	private final String owner = UUID.randomUUID().toString();
	private final String record = "OfflinePerk." + owner + ".Miner";

	@BeforeEach
	void setup() {
		MCPerksMain.plugin = main;
		doReturn(data).when(server).getData();
		when(main.getMcperksServerData()).thenReturn(server);
		when(user.getUUID()).thenReturn(owner);
	}

	@AfterEach
	void restore() {
		MCPerksMain.plugin = previous;
	}

	private static void set(Object target, Class<?> type, String name, Object value) throws Exception {
		Field field = type.getDeclaredField(name);
		field.setAccessible(true);
		field.set(target, value);
	}

	private Perk grant(PerkSystemType type, long deadline) throws Exception {
		Perk grant = mock(Perk.class, CALLS_REAL_METHODS);
		set(grant, Perk.class, "plugin", main);
		set(grant, Perk.class, "effectedPlayers", new ArrayList<String>());
		set(grant, Perk.class, "suspended", new java.util.HashSet<String>());
		doReturn("Miner").when(grant).getPerk();
		doReturn(type).when(grant).getPerkType();
		grant.setActivater(user);
		grant.setEffects(new ArrayList<>());
		grant.setTime(60);
		grant.setExperation(user, deadline);
		grant.setActive(true);
		return grant;
	}

	@Test
	void remainingDuplicateGrantKeepsItsOwnDeadline() throws Exception {
		Perk second = grant(PerkSystemType.ALL, 5000);
		// The first grant ended and cleared the record both of them share.
		data.set("Experation.Miner", 0L);
		assertEquals(0, second.getExperation(user));
		assertEquals(5000, second.getActiveDeadline());
		server.saveOfflinePerk(second);
		assertEquals(5000, data.getLong(record + ".Experiaton"));
	}

	@Test
	void duplicateGrantsSaveTheLongestDeadline() throws Exception {
		server.saveOfflinePerk(grant(PerkSystemType.ALL, 9000));
		server.saveOfflinePerk(grant(PerkSystemType.ALL, 5000));
		assertEquals(9000, data.getLong(record + ".Experiaton"));
		Perk permanent = grant(PerkSystemType.ALL, -1);
		permanent.setTime(-1);
		server.saveOfflinePerk(permanent);
		server.saveOfflinePerk(grant(PerkSystemType.ALL, 9000));
		assertEquals(-1, data.getLong(record + ".Experiaton"));
	}

	@Test
	void shutdownDoesNotNeedTheOwnersStoredData() throws Exception {
		Perk grant = grant(PerkSystemType.PLAYER, 5000);
		clearInvocations(user);
		when(user.getPerkExperation(any())).thenThrow(new IllegalStateException("storage closed"));
		doThrow(new IllegalStateException("storage closed")).when(user).setPerkExperation(any(), anyLong());
		server.saveOfflinePerk(grant);
		grant.suspendForRestart();
		assertEquals(5000, data.getLong(record + ".Experiaton"));
		assertFalse(grant.isActive());
	}

	@Test
	void offlineOwnerIsRestoredWithoutReadingTheirData() throws Exception {
		Perk grant = grant(PerkSystemType.PLAYER, 5000);
		clearInvocations(main);
		try (var bukkit = mockStatic(Bukkit.class)) {
			grant.addEffectedPlayer(owner);
		}
		assertEquals(List.of(owner), grant.getEffectedPlayers());
		verify(main, never()).getMcperksUserManager();
	}

	@Test
	void cleanupRunsImmediatelyOnceTheSchedulerRejectsTasks() {
		Runnable cleanup = mock(Runnable.class);
		BukkitScheduler scheduler = mock(BukkitScheduler.class);
		try (var bukkit = mockStatic(Bukkit.class)) {
			bukkit.when(Bukkit::getScheduler).thenReturn(scheduler);
			when(main.isEnabled()).thenReturn(true);
			Effect.runCleanup(main, cleanup);
			verify(scheduler).runTask(main, cleanup);
			verifyNoInteractions(cleanup);
			when(main.isEnabled()).thenReturn(false);
			Effect.runCleanup(main, cleanup);
			verify(cleanup).run();
			verifyNoMoreInteractions(scheduler);
		}
	}

	@Test
	void cureSpellsChangesPotionEffectsOnTheOwningThread() throws Exception {
		Player player = mock(Player.class);
		try (var bukkit = mockStatic(Bukkit.class); var tasks = mockStatic(OwnerTasks.class)) {
			bukkit.when(() -> Bukkit.getPlayer(UUID.fromString(owner))).thenReturn(player);
			Effect.CureSpells.runEffect(main, grant(PerkSystemType.PLAYER, 5000), user, new ArrayList<>(List.of(owner)));
			tasks.verify(() -> OwnerTasks.run(eq(main), eq(player), any(), any()));
			verifyNoInteractions(player);
		}
	}

	@Test
	void perksStayAvailableWhileAReloadIsRunning() throws Exception {
		PerkHandler handler = mock(PerkHandler.class, CALLS_REAL_METHODS);
		Perk perk = mock(Perk.class);
		set(handler, PerkHandler.class, "plugin", main);
		set(handler, PerkHandler.class, "unloadedPerks", new HashMap<String, String>());
		set(handler, PerkHandler.class, "loadedPerks", new HashMap<>(java.util.Map.of("Miner", perk)));
		List<Perk> seen = new ArrayList<>();
		try (var config = mockStatic(ConfigPerks.class)) {
			ConfigPerks perks = mock(ConfigPerks.class);
			config.when(ConfigPerks::getInstance).thenReturn(perks);
			when(perks.getPerksNames(any())).thenAnswer(call -> {
				seen.add(handler.getPerk("Miner"));
				return new ArrayList<String>();
			});
			handler.reload();
		}
		assertEquals(List.of(perk), seen);
		assertNull(handler.getPerk("Miner"));
	}

	@Test
	void menuForgetsPerksThatAreNoLongerLoaded() throws Exception {
		PerkHandler handler = mock(PerkHandler.class, CALLS_REAL_METHODS);
		HashMap<String, Perk> loaded = new HashMap<>();
		set(handler, PerkHandler.class, "loadedPerks", loaded);
		handler.invPerks = new HashMap<>();
		for (String name : List.of("Alpha", "Beta")) {
			Perk perk = mock(Perk.class);
			when(perk.getName()).thenReturn(name);
			loaded.put(name, perk);
		}
		handler.loadInvPerks();
		assertEquals(2, handler.invPerks.size());
		Perk kept = loaded.get("Alpha");
		loaded.remove("Beta");
		handler.loadInvPerks();
		assertEquals(List.of(kept), new ArrayList<>(handler.invPerks.values()));
	}
}
