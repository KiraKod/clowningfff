package com.clownmod;

import com.clownmod.entity.ClownBossEntity;
import com.clownmod.item.ClownScytheItem;
import net.fabricmc.fabric.api.object.builder.v1.entity.FabricDefaultAttributeRegistry;
import net.fabricmc.fabric.api.itemgroup.v1.ItemGroupEvents;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.SpawnGroup;
import net.minecraft.item.Item;
import net.minecraft.item.ItemGroups;
import net.minecraft.item.SpawnEggItem;
import net.minecraft.registry.Registries;
import net.minecraft.registry.Registry;
import net.minecraft.util.Identifier;

public final class ModEntities {
    public static final EntityType<ClownBossEntity> CLOWN_BOSS = Registry.register(
            Registries.ENTITY_TYPE,
            Identifier.of(ClownMod.MOD_ID, "clown_boss"),
            EntityType.Builder.create(ClownBossEntity::new, SpawnGroup.MONSTER)
                    .dimensions(1.5f, 4.0f)
                    .maxTrackingRange(10)
                    .makeFireImmune()
                    .build("clown_boss"));

    public static final Item CLOWN_BOSS_SPAWN_EGG = Registry.register(
            Registries.ITEM,
            Identifier.of(ClownMod.MOD_ID, "clown_boss_spawn_egg"),
            new SpawnEggItem(CLOWN_BOSS, 0xE02020, 0xFFFFFF, new Item.Settings()));

    public static final Item CLOWN_SCYTHE = Registry.register(
            Registries.ITEM,
            Identifier.of(ClownMod.MOD_ID, "clown_scythe"),
            new ClownScytheItem());

    private ModEntities() {}

    public static void register() {
        FabricDefaultAttributeRegistry.register(CLOWN_BOSS, ClownBossEntity.createClownAttributes());
        ItemGroupEvents.modifyEntriesEvent(ItemGroups.SPAWN_EGGS)
                .register(entries -> entries.add(CLOWN_BOSS_SPAWN_EGG));
        ItemGroupEvents.modifyEntriesEvent(ItemGroups.COMBAT)
                .register(entries -> entries.add(CLOWN_SCYTHE));
    }
}
