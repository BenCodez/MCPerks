package com.bencodez.mcperks.version;

import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.attribute.AttributeModifier;
import org.bukkit.attribute.AttributeModifier.Operation;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.event.entity.EntityDeathEvent;

import com.bencodez.mcperks.MCPerksMain;

public interface VersionHandle {
	public AttributeModifier getModifier(double amount, Operation operation);

	// Older versions have no namespaced modifier key to identify safely.
	default boolean isLegacyAttribute(AttributeModifier modifier) {
		return false;
	}

	public boolean isAttribute(MCPerksMain plugin, AttributeModifier attri);

	public boolean hasDamageSourceMethod();

	public Entity getCausingEntity(EntityDeathEvent event);

	public Attribute getAttribute(String... attributes);

	default AttributeInstance getPlayerAttribute(Player player, String name) {
		Attribute attribute = getAttribute(name, "GENERIC_" + name);
		return attribute == null ? null : player.getAttribute(attribute);
	}
}
