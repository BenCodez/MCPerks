package com.bencodez.mcperks.tests.listeners;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.doCallRealMethod;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Predicate;

import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.inventory.ItemStack;
import org.junit.jupiter.api.Test;

import com.bencodez.mcperks.MCPerksMain;
import com.bencodez.mcperks.configs.Config;
import com.bencodez.mcperks.listeners.EffectListeners;
import com.bencodez.mcperks.perk.Effect;
import com.bencodez.mcperks.perk.EffectHandler;
import com.bencodez.mcperks.perk.Perk;
import com.bencodez.mcperks.perk.PerkHandler;

class PrecisionModeTest {
    private final Config config = mock(Config.class);
    private final YamlConfiguration settings = new YamlConfiguration();

    PrecisionModeTest() {
        when(config.getData()).thenReturn(settings);
        doCallRealMethod().when(config).getPrecisionSuppressedEffects(true);
        doCallRealMethod().when(config).getPrecisionSuppressedEffects(false);
    }

    @Test
    void bundledGlobalSettingsSuppressNothing() throws Exception {
        try (var stream = getClass().getResourceAsStream("/Config.yml")) {
            org.junit.jupiter.api.Assertions.assertNotNull(stream);
            settings.load(new java.io.InputStreamReader(stream, java.nio.charset.StandardCharsets.UTF_8));
            assertEquals(List.of(), settings.get("PrecisionMode.Effects"));
            assertTrue(config.getPrecisionSuppressedEffects(true).isEmpty());
            assertTrue(config.getPrecisionSuppressedEffects(false).isEmpty());
        }
    }

    @Test
    void unconfiguredAndMalformedSettingsLeaveEffectsAvailable() {
        assertTrue(config.getPrecisionSuppressedEffects(true).isEmpty());
        assertTrue(config.getPrecisionSuppressedEffects(false).isEmpty());
        settings.set("PrecisionMode.Condition", "SPRINTING");
        settings.set("PrecisionMode.Effects", List.of("AutoPlant"));
        assertTrue(config.getPrecisionSuppressedEffects(true).isEmpty());
        assertTrue(config.getPrecisionSuppressedEffects(false).isEmpty());
        settings.set("PrecisionMode.Condition", "SNEAKING");
        settings.set("PrecisionMode.Effects", "AutoPlant");
        assertTrue(config.getPrecisionSuppressedEffects(true).isEmpty());
    }

    @Test
    void selectsSupportedEffectsForTheCurrentConditionAndConfiguration() {
        settings.set("PrecisionMode.Condition", " sneaking ");
        settings.set("PrecisionMode.Effects", List.of("autoplant", "AutoPlant", "Fortune", "Fly", "typo"));
        assertEquals(Set.of(Effect.AutoPlant, Effect.Fortune), config.getPrecisionSuppressedEffects(true));
        assertTrue(config.getPrecisionSuppressedEffects(false).isEmpty());

        YamlConfiguration reloaded = new YamlConfiguration();
        reloaded.set("PrecisionMode.Condition", "NOT_SNEAKING");
        reloaded.set("PrecisionMode.Effects", List.of("Farmer"));
        when(config.getData()).thenReturn(reloaded);
        assertEquals(Set.of(Effect.Farmer), config.getPrecisionSuppressedEffects(false));
        assertTrue(config.getPrecisionSuppressedEffects(true).isEmpty());
    }

    @Test
    void selectedEffectsSkipEligibilityWhileRemainingEffectsUseCurrentPlayerAndWorld() {
        settings.set("PrecisionMode.Condition", "SNEAKING");
        settings.set("PrecisionMode.Effects", List.of("TreeHarvest", "AutoPlant", "Fortune"));
        MCPerksMain plugin = mock(MCPerksMain.class);
        PerkHandler perks = mock(PerkHandler.class);
        EffectHandler effects = mock(EffectHandler.class);
        when(plugin.getConfigFile()).thenReturn(config);
        when(plugin.getPerkHandler()).thenReturn(perks);
        when(plugin.getEffectHandler()).thenReturn(effects);
        when(effects.getBlockBreakEvents()).thenReturn(List.of());

        Player player = mock(Player.class);
        UUID id = UUID.randomUUID();
        World world = mock(World.class);
        when(world.getName()).thenReturn("restricted");
        when(player.getUniqueId()).thenReturn(id);
        when(player.getWorld()).thenReturn(world);
        when(player.isSneaking()).thenReturn(true);

        Block block = mock(Block.class);
        BlockBreakEvent event = new BlockBreakEvent(block, player);
        new EffectListeners(plugin).onBlockBreak(event);

        verifyNoInteractions(block);
        verify(perks, never()).effectActive(Effect.AutoPlant, id.toString(), "restricted");
        verify(perks, never()).effectActive(Effect.Fortune, id.toString(), "restricted");
        verify(perks).effectActive(Effect.Farmer, id.toString(), "restricted");
        verify(perks).effectActive(Effect.IncreaseMiningArea, id.toString(), "restricted");
    }

    @Test
    void eligibleFortuneDropsByDefaultAndStopsWhenSuppressedOrIneligible() throws ReflectiveOperationException {
        MCPerksMain plugin = mock(MCPerksMain.class);
        PerkHandler perks = mock(PerkHandler.class);
        EffectHandler effects = mock(EffectHandler.class);
        when(plugin.getConfigFile()).thenReturn(config);
        when(plugin.getPerkHandler()).thenReturn(perks);
        when(plugin.getEffectHandler()).thenReturn(effects);
        when(effects.getBlockBreakEvents()).thenReturn(List.of());

        Player player = mock(Player.class);
        UUID id = UUID.randomUUID();
        World world = mock(World.class);
        World disabledWorld = mock(World.class);
        when(world.getName()).thenReturn("enabled");
        when(disabledWorld.getName()).thenReturn("disabled");
        when(player.getUniqueId()).thenReturn(id);
        when(player.getWorld()).thenReturn(world);
        when(player.isSneaking()).thenReturn(true);

        Perk fortune = mock(Perk.class);
        when(fortune.getEffects()).thenReturn(new ArrayList<>(List.of(Effect.Fortune)));
        when(fortune.getEffectedPlayers()).thenReturn(new ArrayList<>(List.of(id.toString())));
        when(fortune.isNotInDisabledWorld("enabled")).thenReturn(true);
        when(fortune.getBlocks()).thenReturn(new ArrayList<>(List.of(Material.DIAMOND_ORE)));
        when(fortune.getIncreasePercent(Effect.Fortune)).thenReturn(200.0);
        Perk other = mock(Perk.class);
        when(other.getEffects()).thenReturn(new ArrayList<>(List.of(Effect.Fortune)));
        when(other.getEffectedPlayers()).thenReturn(new ArrayList<>(List.of(UUID.randomUUID().toString())));
        when(perks.getActivePerks()).thenReturn(new CopyOnWriteArrayList<>(List.of(fortune, other)));
        when(perks.effectActive(Effect.Fortune, id.toString(), "enabled")).thenReturn(true);

        Block block = mock(Block.class);
        Location location = new Location(world, 12, 64, 8);
        ItemStack tool = mock(ItemStack.class);
        ItemStack drop = mock(ItemStack.class);
        when(player.getItemInHand()).thenReturn(tool);
        when(block.getType()).thenReturn(Material.DIAMOND_ORE);
        when(block.getLocation()).thenReturn(location);
        when(block.getDrops(tool)).thenReturn(List.of(drop));
        when(drop.getAmount()).thenReturn(1);
        EffectListeners listener = new EffectListeners(plugin);
        Method handleBreak = EffectListeners.class.getDeclaredMethod("onBlockBreak", BlockBreakEvent.class,
                Predicate.class);
        handleBreak.setAccessible(true);
        Predicate<Block> isLog = candidate -> candidate.getType() == Material.OAK_LOG;

        handleBreak.invoke(listener, new BlockBreakEvent(block, player), isLog);
        verify(perks, never()).effectActive(Effect.TreeHarvest, id.toString(), "enabled");
        verify(drop).setAmount(2);
        verify(other, never()).getIncreasePercent(Effect.Fortune);
        verify(world).dropItemNaturally(location, drop);

        settings.set("PrecisionMode.Condition", "SNEAKING");
        settings.set("PrecisionMode.Effects", List.of("Fortune"));
        handleBreak.invoke(listener, new BlockBreakEvent(block, player), isLog);
        verify(world, times(1)).dropItemNaturally(location, drop);

        when(player.isSneaking()).thenReturn(false);
        handleBreak.invoke(listener, new BlockBreakEvent(block, player), isLog);
        verify(world, times(2)).dropItemNaturally(location, drop);

        when(player.getWorld()).thenReturn(disabledWorld);
        handleBreak.invoke(listener, new BlockBreakEvent(block, player), isLog);
        verify(perks).effectActive(Effect.Fortune, id.toString(), "disabled");
        verify(disabledWorld, never()).dropItemNaturally(location, drop);

        when(player.getWorld()).thenReturn(world);
        when(perks.effectActive(Effect.Fortune, id.toString(), "enabled")).thenReturn(false);
        handleBreak.invoke(listener, new BlockBreakEvent(block, player), isLog);
        verify(world, times(2)).dropItemNaturally(location, drop);
    }

    @Test
    void cancelledBreakDoesNotConsultPrecisionOrPerks() {
        MCPerksMain plugin = mock(MCPerksMain.class);
        Player player = mock(Player.class);
        BlockBreakEvent event = new BlockBreakEvent(mock(Block.class), player);
        event.setCancelled(true);

        new EffectListeners(plugin).onBlockBreak(event);

        verifyNoInteractions(plugin, player);
    }
}
