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
    public static final SoundEvent MUSIC_THEME = reg("boss_theme");
    public static final SoundEvent MUSIC_RAGE = reg("boss_rage");
    public static final SoundEvent VOICE_1 = reg("voice_1");
    public static final SoundEvent VOICE_2 = reg("voice_2");
    public static final SoundEvent VOICE_3 = reg("voice_3");
    public static final SoundEvent VOICE_4 = reg("voice_4");
    public static final SoundEvent VOICE_DEATH = reg("voice_death");
    public static final SoundEvent TAUNT_1 = reg("taunt_1");
    public static final SoundEvent TAUNT_2 = reg("taunt_2");
    public static final SoundEvent TAUNT_3 = reg("taunt_3");
    public static final SoundEvent SLOT = reg("slot_machine");
    public static final SoundEvent BALLOON_POP = reg("balloon_pop");
    public static final SoundEvent BOING = reg("boing");
    public static final SoundEvent WHISTLE = reg("slide_whistle");
    public static final SoundEvent CYMBAL = reg("cymbal");
    public static final SoundEvent KAZOO = reg("kazoo_laugh");
    public static final SoundEvent VOICE_INTRO = reg("voice_intro");
    public static final SoundEvent VOICE_HALF = reg("voice_half");
    /** Répliques de phase 1 : [émotion][variante]. */
    public static final SoundEvent[][] EMO_VOICE = {
            { reg("voice_e0a"), reg("voice_e0b") },
            { reg("voice_e1a"), reg("voice_e1b") },
            { reg("voice_e2a"), reg("voice_e2b") },
            { reg("voice_e3a"), reg("voice_e3b") } };

    private ModSounds() {}

    private static SoundEvent reg(String name) {
        Identifier id = Identifier.of(ClownMod.MOD_ID, name);
        return Registry.register(Registries.SOUND_EVENT, id, SoundEvent.of(id));
    }

    /** Appelé au démarrage pour forcer l'enregistrement. */
    public static void init() {}
}
