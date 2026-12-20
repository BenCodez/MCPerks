package com.bencodez.mcperks.tests;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import org.junit.jupiter.api.Test;

import com.bencodez.mcperks.perk.*;
import com.bencodez.mcperks.configs.*;

class ActivationAccountingTest {
	private final com.bencodez.mcperks.userapi.MCPerksUser user = mock(com.bencodez.mcperks.userapi.MCPerksUser.class);

	@Test
	void prefersSpecificCreditAndCountsOneUse() throws Exception {
		var main = mock(com.bencodez.mcperks.MCPerksMain.class, RETURNS_DEEP_STUBS);
		Perk perk = mock(Perk.class);
		var field = Perk.class.getDeclaredField("plugin");
		field.setAccessible(true);
		field.set(perk, main);
		when(perk.getPerk()).thenReturn("Miner");
		when(perk.getLimit()).thenReturn(3);
		when(perk.getServerWideCoolDown()).thenReturn(3600);
		doCallRealMethod().when(perk).setServerCoolDownTime(anyLong());
		var server = main.getMcperksServerData();
		var yaml = new org.bukkit.configuration.file.YamlConfiguration();
		when(server.getData()).thenReturn(yaml);
		var saved = new java.util.concurrent.atomic.AtomicLong();
		doAnswer(call -> {
			saved.set(yaml.getLong("Miner.CoolDown"));
			return null;
		}).when(server).saveData();
		when(user.getActivations("Miner")).thenReturn(1);
		when(user.getActivations()).thenReturn(2);
		when(user.getPerkTimesUsed(perk)).thenReturn(2);
		when(main.getConfigFile().getLimitActivations()).thenReturn(true);
		when(main.getPerkHandler().getActivePerks()).thenReturn(new java.util.concurrent.CopyOnWriteArrayList<>());
		var handler = main.getPerkHandler();
		doAnswer(call -> {
			call.getArgument(4, Runnable.class).run();
			return null;
		}).when(handler).activePerk(eq(perk), eq(user), anyInt(), isNull(), any(Runnable.class));
		doCallRealMethod().when(perk).runPerkPerk(user, false);
		perk.runPerkPerk(user, false);
		verify(user).addActivation("Miner", -1);
		verify(user, never()).addActivation(anyInt());
		verify(user).setPerkTimesUsed(perk, 3);
		verify(server).saveData();
		assertTrue(saved.get() > System.currentTimeMillis());
		assertEquals(yaml.getLong("Miner.CoolDown"), saved.get());
	}

	@Test
	void historyIsOptInAndAppendsStrings() {
		var main = mock(com.bencodez.mcperks.MCPerksMain.class, RETURNS_DEEP_STUBS);
		var data = new org.bukkit.configuration.file.YamlConfiguration();
		var history = spy(new com.bencodez.mcperks.data.ServerData(main));
		doReturn(data).when(history).getData();
		doNothing().when(history).saveData();
		history.addPerkHistory("ignored");
		assertFalse(data.contains("PerkHistory"));
		when(main.getConfigFile().getData().getBoolean("StorePerkHistory", false)).thenReturn(true);
		history.addPerkHistory("first");
		history.addPerkHistory("second");
		assertTrue(data.getValues(true).containsValue(java.util.List.of("first", "second")));
	}

	@Test
	void queueKeepsFirstRequestAndPlayerOrder() throws Exception {
		var handler = mock(PerkHandler.class);
		handler.que = new java.util.LinkedHashMap<>();
		doCallRealMethod().when(handler).enqueue(any(), any());
		var next = mock(com.bencodez.mcperks.userapi.MCPerksUser.class);
		when(user.getUUID()).thenReturn("one");
		when(next.getUUID()).thenReturn("two");
		var first = mock(Perk.class);
		var second = mock(Perk.class);
		assertTrue(handler.enqueue(user, first));
		assertFalse(handler.enqueue(user, second));
		assertTrue(handler.enqueue(next, second));
		assertEquals(java.util.List.of(first, second), new java.util.ArrayList<>(handler.que.values()));
	}

	@Test
	void refundsOnlyBeforeDispatch() throws Exception {
		var main = mock(com.bencodez.mcperks.MCPerksMain.class, RETURNS_DEEP_STUBS);
		var perk = mock(Perk.class);
		var field = Perk.class.getDeclaredField("plugin");
		field.setAccessible(true);
		field.set(perk, main);
		when(perk.getPerk()).thenReturn("Rewards");
		when(user.getActivations()).thenReturn(2);
		when(main.getConfigFile().getLimitActivations()).thenReturn(true);
		var handler = main.getPerkHandler();
		when(handler.getActivePerks()).thenReturn(new java.util.concurrent.CopyOnWriteArrayList<>());
		doCallRealMethod().when(perk).runPerkPerk(user, false);
		doThrow(new IllegalArgumentException("before dispatch")).doAnswer(call -> {
			call.getArgument(4, Runnable.class).run();
			throw new IllegalStateException("second effect failed");
		}).when(handler).activePerk(eq(perk), eq(user), anyInt(), isNull(), any(Runnable.class));
		assertThrows(IllegalArgumentException.class, () -> perk.runPerkPerk(user, false));
		verify(user).addActivation(1);
		verify(user, never()).setPerkCoolDown(eq(perk), anyLong());
		assertThrows(IllegalStateException.class, () -> perk.runPerkPerk(user, false));
		verify(user, times(2)).addActivation(-1);
		verify(user, times(1)).addActivation(1);
		verify(user).setPerkCoolDown(eq(perk), anyLong());
	}
}
