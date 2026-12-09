package com.clownmod.item;

import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.SwordItem;
import net.minecraft.item.ToolMaterials;
import net.minecraft.util.Rarity;

/** La faux du Clown Écarlate : arme rare lâchée par le boss. Chaque coup fane la cible (Wither). */
public class ClownScytheItem extends SwordItem {
    public ClownScytheItem() {
        super(ToolMaterials.NETHERITE, new Item.Settings()
                .rarity(Rarity.EPIC)
                .fireproof()
                .attributeModifiers(SwordItem.createAttributeModifiers(ToolMaterials.NETHERITE, 5, -3.0f)));
    }

    @Override
    public boolean postHit(ItemStack stack, LivingEntity target, LivingEntity attacker) {
        target.addStatusEffect(new StatusEffectInstance(StatusEffects.WITHER, 60, 0), attacker);
        return super.postHit(stack, target, attacker);
    }
}
