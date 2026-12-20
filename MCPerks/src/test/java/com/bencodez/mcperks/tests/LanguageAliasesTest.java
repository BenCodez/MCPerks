package com.bencodez.mcperks.tests;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import org.junit.jupiter.api.Test;

import com.bencodez.mcperks.perk.*;
import com.bencodez.mcperks.configs.*;

class LanguageAliasesTest {
	@Test
	void correctedNamesOverrideOldSpellings() {
		var yaml = new org.bukkit.configuration.file.YamlConfiguration();
		Lang lang = mock(Lang.class, CALLS_REAL_METHODS);
		doReturn(yaml).when(lang).getData();
		yaml.set("PerkAddedToQue", "old");
		yaml.set("PerkAlreayActive", "old");
		assertEquals("old", lang.getPerkAddedToQue());
		assertEquals("old", lang.getPerkAlreayActive());
		yaml.set("PerkAddedToQueue", "new");
		yaml.set("PerkAlreadyActive", "new");
		assertEquals("new", lang.getPerkAddedToQue());
		assertEquals("new", lang.getPerkAlreayActive());
	}
}
