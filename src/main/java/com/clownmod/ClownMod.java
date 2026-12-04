package com.clownmod;

import net.fabricmc.api.ModInitializer;

public class ClownMod implements ModInitializer {
    public static final String MOD_ID = "clownmod";

    @Override
    public void onInitialize() {
        ModSounds.init();
        ModEntities.register();
    }
}
