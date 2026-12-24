package com.bencodez.mcperks.tests.listeners;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CopyOnWriteArrayList;

import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.BlockState;
import org.bukkit.entity.Item;
import org.bukkit.entity.Player;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockDropItemEvent;
import org.bukkit.inventory.FurnaceRecipe;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.Recipe;
import org.bukkit.inventory.RecipeChoice;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

import com.bencodez.mcperks.MCPerksMain;
import com.bencodez.mcperks.effects.AutoPlant;
import com.bencodez.mcperks.effects.TreeHarvestEffect;
import com.bencodez.mcperks.listeners.EffectListeners;
import com.bencodez.mcperks.listeners.RightClickHarvest;
import com.bencodez.mcperks.perk.Effect;
import com.bencodez.mcperks.perk.Perk;
import com.bencodez.mcperks.userapi.MCPerksUser;

class PerkOwnershipTest {
	private final MCPerksMain plugin = mock(MCPerksMain.class, RETURNS_DEEP_STUBS);
	private final Player player = mock(Player.class);
	private final World world = mock(World.class);
	private final Block block = mock(Block.class);
	private final UUID id = UUID.randomUUID();
	private final CopyOnWriteArrayList<Perk> active = new CopyOnWriteArrayList<>();

	@BeforeEach
	void setup() {
		when(player.getUniqueId()).thenReturn(id);
		when(player.getWorld()).thenReturn(world);
		when(world.getName()).thenReturn("world");
		when(plugin.getPerkHandler().getActivePerks()).thenReturn(active);
	}

	private Perk grant(UUID owner, Effect effect) {
		Perk grant = mock(Perk.class);
		when(grant.getEffects()).thenReturn(new ArrayList<>(List.of(effect)));
		when(grant.getEffectedPlayers()).thenReturn(new ArrayList<>(List.of(owner.toString())));
		when(grant.isNotInDisabledWorld("world")).thenReturn(true);
		when(plugin.getPerkHandler().effectActive(effect, id.toString(), "world")).thenReturn(true);
		active.add(grant);
		return grant;
	}

	@ParameterizedTest
	@EnumSource(names = { "TreeHarvest", "AutoPlant" })
	void usesTheBreakingPlayersOwnPerk(Effect effect) throws Exception {
		grant(UUID.randomUUID(), effect);
		Perk own = grant(id, effect);
		List<Object> used = new ArrayList<>();
		Class<?> type = effect == Effect.TreeHarvest ? TreeHarvestEffect.class : AutoPlant.class;
		var listener = new EffectListeners(plugin);
		var handle = EffectListeners.class.getDeclaredMethod("onBlockBreak", BlockBreakEvent.class,
				java.util.function.Predicate.class);
		handle.setAccessible(true);
		try (var created = mockConstruction(type, (made, context) -> used.add(context.arguments().get(3)))) {
			java.util.function.Predicate<Block> log = broken -> effect == Effect.TreeHarvest;
			handle.invoke(listener, new BlockBreakEvent(block, player), log);
		}
		assertEquals(List.of(own), used);
	}

	@Test
	void pickupCollectsDropsThatCannotBeSmelted() {
		grant(id, Effect.InstantSmelt);
		grant(id, Effect.AutoPickupItems);
		ItemStack ore = mock(ItemStack.class);
		ItemStack ingot = mock(ItemStack.class);
		ItemStack diamond = mock(ItemStack.class);
		when(ore.getAmount()).thenReturn(1);
		FurnaceRecipe recipe = mock(FurnaceRecipe.class);
		RecipeChoice input = mock(RecipeChoice.class);
		when(input.test(ore)).thenReturn(true);
		when(recipe.getInputChoice()).thenReturn(input);
		when(recipe.getResult()).thenReturn(ingot);
		when(plugin.getServer().recipeIterator()).thenAnswer(call -> List.<Recipe>of(recipe).iterator());
		MCPerksUser user = mock(MCPerksUser.class);
		when(plugin.getMcperksUserManager().getMCPerksUser(player)).thenReturn(user);
		Item oreDrop = mock(Item.class);
		Item diamondDrop = mock(Item.class);
		when(oreDrop.getItemStack()).thenReturn(ore);
		when(diamondDrop.getItemStack()).thenReturn(diamond);
		var event = new BlockDropItemEvent(block, mock(BlockState.class), player,
				new ArrayList<>(List.of(oreDrop, diamondDrop)));

		new EffectListeners(plugin, mock(RightClickHarvest.class)).onBlockDropItem(event);

		verify(user).giveItems(ingot);
		verify(user).giveItems(new ItemStack[] { diamond });
		verifyNoMoreInteractions(user);
		assertTrue(event.isCancelled());
	}
}
