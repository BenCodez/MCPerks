package com.bencodez.mcperks.tests.effects;

import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.mockito.Mockito.CALLS_REAL_METHODS;
import static org.mockito.Mockito.mock;

import org.bukkit.Material;
import org.junit.jupiter.api.Test;

import com.bencodez.mcperks.effects.TreeHarvestEffect;

class TreeHarvestEffectTest {

	private final TreeHarvestEffect effect = mock(TreeHarvestEffect.class, CALLS_REAL_METHODS);

	@Test
	void poplarLogReplantsWithPoplarSapling() {
		assertSame(Material.POPLAR_SAPLING, effect.getSapling(Material.POPLAR_LOG));
	}

	@Test
	void keepsExistingSaplingAndPropaguleMappings() {
		assertSame(Material.OAK_SAPLING, effect.getSapling(Material.OAK_LOG));
		assertSame(Material.MANGROVE_PROPAGULE, effect.getSapling(Material.MANGROVE_LOG));
	}

	@Test
	void strippedLogsHaveNoSaplingMapping() {
		assertNull(effect.getSapling(Material.STRIPPED_OAK_LOG));
	}
}
