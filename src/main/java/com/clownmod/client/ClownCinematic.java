package com.clownmod.client;

import com.clownmod.entity.ClownBossEntity;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;

/**
 * Mode cinématique côté client : pendant l'apparition du boss, des bandes noires (format cinéma)
 * glissent en haut et en bas de l'écran. (Le serveur fige le joueur et braque sa caméra sur le boss.)
 */
public final class ClownCinematic {
    private static float bars = 0f;

    private ClownCinematic() {}

    public static void tick(MinecraftClient client) {
        boolean active = false;
        if (client.player != null && client.world != null) {
            active = !client.world.getEntitiesByClass(ClownBossEntity.class,
                    client.player.getBoundingBox().expand(40),
                    boss -> boss.getAction() == ClownBossEntity.ACT_SPAWN).isEmpty();
        }
        bars = Math.max(0f, Math.min(1f, bars + (active ? 0.08f : -0.08f)));
    }

    public static void render(DrawContext context) {
        if (bars <= 0.001f) return;
        float eased = bars * bars * (3f - 2f * bars);
        int w = context.getScaledWindowWidth();
        int h = context.getScaledWindowHeight();
        int bh = (int) (h * 0.13f * eased);
        context.fill(0, 0, w, bh, 0xFF000000);
        context.fill(0, h - bh, w, h, 0xFF000000);
    }
}
