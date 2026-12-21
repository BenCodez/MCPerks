package com.bencodez.mcperks.tests.perk;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.*;

import java.lang.reflect.Field;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.TimeUnit;

import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.MockedStatic;

import com.bencodez.mcperks.MCPerksMain;
import com.bencodez.mcperks.configs.ConfigPerks;
import com.bencodez.mcperks.data.ServerData;
import com.bencodez.mcperks.perk.Perk;
import com.bencodez.mcperks.perk.PerkHandler;
import com.bencodez.mcperks.perk.PerkSystemType;
import com.bencodez.mcperks.userapi.MCPerksUser;

class PendingRestoreTest {
	private final MCPerksMain main = mock(MCPerksMain.class, RETURNS_DEEP_STUBS);
	private final Perk perk = mock(Perk.class, CALLS_REAL_METHODS);
	private final MCPerksUser user = mock(MCPerksUser.class);
	private final YamlConfiguration data = new YamlConfiguration();
	private final String owner = UUID.randomUUID().toString();
	private final String path = "OfflinePerk." + owner + ".Miner";

	@BeforeEach
	void setup() throws Exception {
		Field field = Perk.class.getDeclaredField("plugin");
		field.setAccessible(true);
		field.set(perk, main);
		doReturn("Miner").when(perk).getPerk();
		doReturn(PerkSystemType.PLAYER).when(perk).getPerkType();
		when(user.getUUID()).thenReturn(owner);
		when(main.getMcperksServerData().getData()).thenReturn(data);
		when(main.getMcperksUserManager().getMCPerksUser("Alex")).thenReturn(user);
	}

	@Test
	void differentPerkWaitsWithoutSpendingCreditUntilLookupFinishes() throws Exception {
		ConcurrentHashMap<String, Long> lookups = new ConcurrentHashMap<>();
		Field field = MCPerksMain.class.getDeclaredField("restoring");
		field.setAccessible(true);
		field.set(main, lookups);
		doCallRealMethod().when(main).hasPendingRestores();
		lookups.put("OfflinePerk." + owner + ".Fly", -1L);
		when(main.getConfigFile().getPerkQue()).thenReturn(true);
		when(main.getConfigFile().getLimitActivations()).thenReturn(true);
		when(user.getActivations()).thenReturn(1);
		PerkHandler handler = main.getPerkHandler();
		when(handler.getActivePerks()).thenReturn(new CopyOnWriteArrayList<>());
		when(handler.enqueue(user, perk)).thenReturn(true);
		try (MockedStatic<ConfigPerks> config = mockStatic(ConfigPerks.class)) {
			ConfigPerks messages = mock(ConfigPerks.class);
			config.when(ConfigPerks::getInstance).thenReturn(messages);
			perk.runPerkPerk(user, false);
		}
		verify(handler).enqueue(user, perk);
		verify(user, never()).addActivation(anyInt());
		verify(user, never()).setPerkCoolDown(eq(perk), anyLong());
		lookups.put("expired", 1L);
		when(main.isEnabled()).thenReturn(true);
		java.lang.reflect.Method finish = MCPerksMain.class.getDeclaredMethod("finishRestore", String.class, PerkHandler.class);
		finish.setAccessible(true);
		finish.invoke(main, "OfflinePerk." + owner + ".Fly", handler);
		verify(handler).checkQue();
		assertEquals(false, main.hasPendingRestores());
	}

	@Test
	void restoreWritesCoalesceAndFlushBeforeReloadOrShutdown() {
		ServerData server = spy(new ServerData(main));
		doReturn(data).when(server).getData();
		for (int i = 0; i < 50; i++) {
			server.setPerkExperation(perk, i, true);
			server.queueRestoreSave();
		}
		assertEquals(49L, data.getLong("Experation.Miner"));
		ArgumentCaptor<Runnable> task = ArgumentCaptor.forClass(Runnable.class);
		verify(main.getBukkitScheduler()).runTaskLater(eq(main), task.capture(), eq(1L), eq(TimeUnit.SECONDS));
		verify(main.getServerDataFile(), never()).saveData();
		task.getValue().run();
		verify(main.getServerDataFile()).saveData();
		server.queueRestoreSave();
		server.reloadData();
		verify(main.getServerDataFile(), times(2)).saveData();
		server.queueRestoreSave();
		server.flushRestoreSave();
		server.flushRestoreSave();
		verify(main.getServerDataFile(), times(3)).saveData();
	}

	@Test
	void savedDurationReservesSlotBeforeChargingOrForcing() {
		long deadline = System.currentTimeMillis() + 60000;
		data.set(path + ".Experiaton", deadline);
		PerkHandler handler = main.getPerkHandler();
		try (MockedStatic<ConfigPerks> config = mockStatic(ConfigPerks.class)) {
			ConfigPerks messages = mock(ConfigPerks.class);
			config.when(ConfigPerks::getInstance).thenReturn(messages);
			when(messages.getPerkAlreayActive("Miner")).thenReturn("pending");
			perk.runPerk(user);
			perk.runPerkPerk(user, false);
			perk.forcePerk("Alex", 60);
			perk.activatePerk(user, 60);
			verify(user, times(4)).sendMessage("pending");
			verify(user, never()).addActivation(anyInt());
			verify(user, never()).addActivation(anyString(), anyInt());
			verify(user, never()).setPerkCoolDown(eq(perk), anyLong());
			verifyNoInteractions(handler);
			assertEquals(deadline, data.getLong(path + ".Experiaton"));
		}
		data.set(path, null);
		perk.activatePerk(user, 60);
		verify(handler).activePerk(perk, user, 60, null);
	}

	@Test
	void permanentGlobalReservesAllOwnersUntilExpiredOrCleared() {
		data.set(path + ".Experiaton", -1L);
		when(user.getUUID()).thenReturn(UUID.randomUUID().toString());
		perk.activatePerk(user, 30);
		doReturn(PerkSystemType.ALL).when(perk).getPerkType();
		try (MockedStatic<ConfigPerks> config = mockStatic(ConfigPerks.class)) {
			ConfigPerks messages = mock(ConfigPerks.class);
			config.when(ConfigPerks::getInstance).thenReturn(messages);
			when(messages.getPerkAlreayActive("Miner")).thenReturn("pending");
			perk.activatePerk(user, 40);
			verify(user).sendMessage("pending");
			verify(main).retryOfflinePerk(owner, "Miner");
		}
		data.set(path + ".Experiaton", 1L);
		perk.activatePerk(user, 50);
		PerkHandler handler = main.getPerkHandler();
		verify(handler).activePerk(perk, user, 30, null);
		verify(handler, never()).activePerk(perk, user, 40, null);
		verify(handler).activePerk(perk, user, 50, null);
	}
}
