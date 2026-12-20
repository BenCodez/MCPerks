package com.bencodez.mcperks.version;

import org.bukkit.NamespacedKey;
import org.bukkit.Registry;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeModifier;
import org.bukkit.attribute.AttributeModifier.Operation;
import org.bukkit.entity.Entity;
import org.bukkit.event.entity.EntityDeathEvent;
import org.bukkit.inventory.EquipmentSlotGroup;

import com.bencodez.mcperks.MCPerksMain;

public class Post123VersionHandle implements VersionHandle {

	@Override
	public AttributeModifier getModifier(double amount, Operation operation) {
		return new AttributeModifier(NamespacedKey.fromString("grant/" + java.util.UUID.randomUUID(), MCPerksMain.getInstance()), amount, operation,
				EquipmentSlotGroup.ANY);
	}

	@Override
	public boolean isLegacyAttribute(AttributeModifier modifier) {
		return "mcperks:mcperks".equals(modifier.getKey().toString());
	}

	@Override
	public boolean isAttribute(MCPerksMain plugin, AttributeModifier attri) {
		NamespacedKey legacy = new NamespacedKey(plugin, "mcperks");
		return attri.getKey().equals(legacy) || (legacy.getNamespace().equals(attri.getKey().getNamespace())
				&& attri.getKey().getKey().startsWith("grant/"));
	}

	@Override
	public boolean hasDamageSourceMethod() {
		return true;
	}

	@Override
	public Entity getCausingEntity(EntityDeathEvent event) {
		return event.getDamageSource().getCausingEntity();
	}

	@Override
	public Attribute getAttribute(String... attributes) {
		for (String str : attributes) {
			try {
				Attribute att = Registry.ATTRIBUTE
						.get(NamespacedKey.fromString(str.toLowerCase()));
				if (att != null) {
					return att;
				}
			} catch (Exception e) {

			}
		}
		return null;
	}

}
