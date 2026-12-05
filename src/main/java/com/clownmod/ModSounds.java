package com.clownmod;

import net.minecraft.registry.Registries;
import net.minecraft.registry.Registry;
import net.minecraft.sound.SoundEvent;
import net.minecraft.util.Identifier;

/** Sons personnalisés du Clown Boss (fichiers .ogg dans assets/clownmod/sounds). */
public final class ModSounds {
    public static final SoundEvent LAUGH = reg("laugh");
    public static final SoundEvent LAUGH_LOW = reg("laugh_low");
    public static final SoundEvent GIGGLE = reg("giggle");
    public static final SoundEvent HURT = reg("hurt");
    public static final SoundEvent GROWL = reg("growl");
    public static final SoundEvent SOB = reg("sob");
    public static final SoundEvent MUSIC_BOX = reg("music_box");
    public static final SoundEvent HEAD_SPIN = reg("head_spin");
    public static final SoundEvent SQUEAK = reg("squeak");
    public static final SoundEvent HONK = reg("honk");
    public static final SoundEvent WHISPER = reg("whisper");
    public static final SoundEvent GLITCH = reg("glitch");
    public static final SoundEvent DEATH = reg("death");
    public static final SoundEvent SCYTHE_SWING = reg("scythe_swing");
    public static final SoundEvent HEAD_EXPLODE = reg("head_explode");
    public static final SoundEvent ROAR = reg("rage_roar");

    private ModSounds() {}

    private static SoundEvent reg(String name) {
        Identifier id = Identifier.of(ClownMod.MOD_ID, name);
        return Registry.register(Registries.SOUND_EVENT, id, SoundEvent.of(id));
    }

    /** Appelé au démarrage pour forcer l'enregistrement. */
    public static void init() {}
}
