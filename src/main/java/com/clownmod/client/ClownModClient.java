package com.clownmod.client;

import com.clownmod.ModEntities;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.rendering.v1.EntityModelLayerRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.EntityRendererRegistry;

public class ClownModClient implements ClientModInitializer {
    @Override
    public void onInitializeClient() {
        EntityModelLayerRegistry.registerModelLayer(ClownBossModel.LAYER, ClownBossModel::getTexturedModelData);
        EntityRendererRegistry.register(ModEntities.CLOWN_BOSS, ClownBossRenderer::new);
    }
}
