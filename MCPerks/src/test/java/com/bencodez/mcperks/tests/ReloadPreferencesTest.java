package com.bencodez.mcperks.tests;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

import java.util.List;
import java.util.UUID;

import org.bukkit.entity.Player;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.bencodez.advancedcore.api.user.UserData;
import com.bencodez.mcperks.MCPerksMain;
import com.bencodez.mcperks.userapi.MCPerksUser;
import com.bencodez.mcperks.userapi.UserManager;

class ReloadPreferencesTest {
	private final MCPerksMain main = mock(MCPerksMain.class);
	private final UserData data = mock(UserData.class);
	private final Player player = mock(Player.class);
	private final UUID id = UUID.randomUUID();
	private UserManager users;

	@BeforeEach
	void setup() {
		users = spy(new UserManager(main));
		when(main.getMcperksUserManager()).thenReturn(users);
		when(player.getUniqueId()).thenReturn(id);
		doAnswer(call -> user()).when(users).getMCPerksUser(player);
		when(data.getBoolean(anyString())).thenCallRealMethod();
	}

	private MCPerksUser user() throws Exception {
		MCPerksUser user = mock(MCPerksUser.class, CALLS_REAL_METHODS);
		java.lang.reflect.Field plugin = MCPerksUser.class.getDeclaredField("plugin");
		plugin.setAccessible(true);
		plugin.set(user, main);
		doReturn(data).when(user).getData();
		doReturn(id.toString()).when(user).getUUID();
		return user;
	}

	private void storageUnavailable() {
		when(data.getString(anyString())).thenThrow(new IllegalStateException("Shared user storage must run on a worker"));
	}

	@Test
	void preferencesStayReadableWhileStorageReloads() throws Exception {
		when(data.getString("IgnoreEffects")).thenReturn("true");
		when(data.getString("UseBossBar")).thenReturn("false");
		users.holdPreferences(List.of(player));
		storageUnavailable();
		assertTrue(user().isIgnorePerkEffects());
		assertFalse(user().isUseBossBar());
	}

	@Test
	void unsetPreferencesKeepTheirDefaultsWhileStorageReloads() throws Exception {
		users.holdPreferences(List.of(player));
		storageUnavailable();
		assertFalse(user().isIgnorePerkEffects());
		assertTrue(user().isUseBossBar());
	}

	@Test
	void aChangeMadeWhileStorageReloadsIsSeen() throws Exception {
		when(data.getString("IgnoreEffects")).thenReturn("false");
		users.holdPreferences(List.of(player));
		storageUnavailable();
		user().setIgnoreEffects(true);
		user().setUseBossBar(false);
		assertTrue(user().isIgnorePerkEffects());
		assertFalse(user().isUseBossBar());
	}

	@Test
	void storedValuesWinOnceStorageIsBack() throws Exception {
		when(data.getString("IgnoreEffects")).thenReturn("false");
		users.holdPreferences(List.of(player));
		when(data.getString("IgnoreEffects")).thenReturn("true");
		assertTrue(user().isIgnorePerkEffects());
	}

	@Test
	void aSecondReloadBeforeTheFirstFinishesKeepsTheHeldValues() throws Exception {
		when(data.getString("IgnoreEffects")).thenReturn("true");
		users.holdPreferences(List.of(player));
		storageUnavailable();
		users.holdPreferences(List.of(player));
		assertTrue(user().isIgnorePerkEffects());
	}

	@Test
	void unknownPlayersAndBalancesStillReportUnavailableStorage() throws Exception {
		storageUnavailable();
		when(data.getInt(anyString())).thenThrow(new IllegalStateException("Shared user storage must run on a worker"));
		users.holdPreferences(List.of(player));
		assertThrows(IllegalStateException.class, () -> user().isIgnorePerkEffects());
		assertThrows(IllegalStateException.class, () -> user().getActivations());
	}
}
