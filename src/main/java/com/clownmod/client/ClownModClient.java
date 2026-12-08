package com.clownmod.client;

import com.clownmod.ModEntities;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.rendering.v1.EntityModelLayerRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.EntityRendererRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.HudRenderCallback;

public class ClownModClient implements ClientModInitializer {
    @Override
    public void onInitializeClient() {
        EntityModelLayerRegistry.registerModelLayer(ClownBossModel.LAYER, ClownBossModel::getTexturedModelData);
        EntityRendererRegistry.register(ModEntities.CLOWN_BOSS, ClownBossRenderer::new);
        ClientTickEvents.END_CLIENT_TICK.register(ClownCinematic::tick);
        HudRenderCallback.EVENT.register((context, tickCounter) -> ClownCinematic.render(context));
    }
}
