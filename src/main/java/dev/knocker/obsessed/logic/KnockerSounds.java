package dev.knocker.obsessed.logic;

import dev.knocker.obsessed.Config;
import dev.knocker.obsessed.registry.ModSounds;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;

/**
 * Sonidos cortos ligados a lo que dice y hace. Solo los oye el jugador al que le habla (no son posicionales), asi
 * que cada frase "pesa" sin llenar el mundo de ruido. El tono cambia con el vinculo y con la forma de la frase.
 */
public final class KnockerSounds {
    private static final float[] TIER_PITCH = {0.70F, 0.85F, 1.00F, 1.12F};

    private KnockerSounds() {}

    /** El pequeno "murmullo" que acompana cada frase. */
    public static void speak(ServerPlayer p, int tier, boolean love, String line) {
        if (!Config.SPEECH_SOUNDS.get() || p == null || p.hasDisconnected()) return;
        RandomSource r = p.getRandom();
        String t = line == null ? "" : line.trim();
        int t3 = Math.max(0, Math.min(3, tier));
        float pitch = TIER_PITCH[t3] + (r.nextFloat() - 0.5F) * 0.16F;
        float vol = 0.32F;

        if (t.equals("...") || t.equals("\u2026")) {
            p.playNotifySound(ModSounds.BREATH.get(), SoundSource.NEUTRAL, 0.35F, 0.9F + r.nextFloat() * 0.2F);
            return;
        }
        if (t.endsWith("?")) pitch += 0.14F;             // pregunta: sube al final
        if (t.endsWith("!")) { pitch += 0.08F; vol = 0.42F; }
        if (t.length() > 70) pitch -= 0.06F;             // frase larga: mas grave y lenta
        if (love) {
            pitch = 1.25F + r.nextFloat() * 0.2F;
            vol = 0.24F;
            p.playNotifySound(SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.NEUTRAL, 0.18F, 1.55F + r.nextFloat() * 0.25F);
        }
        p.playNotifySound(ModSounds.IDLE.get(), SoundSource.NEUTRAL, vol, clamp(pitch));
    }

    /** Sonido de apertura segun el tipo de evento al que reacciona (el nombre del grupo de dialogo). */
    public static void event(ServerPlayer p, String pool) {
        if (!Config.SPEECH_SOUNDS.get() || p == null || p.hasDisconnected()) return;
        RandomSource r = p.getRandom();
        SoundEvent s;
        float vol;
        float pitch;
        if (pool.startsWith("evDeath")) {
            s = ModSounds.BREATH.get(); vol = 0.6F; pitch = 0.6F;
        } else if (pool.equals("evThunder") || pool.equals("evLightning") || pool.equals("evCreeper")
                || pool.equals("evSkeleton") || pool.equals("evWarden") || pool.equals("evEnderman")) {
            s = ModSounds.SCARE.get(); vol = 0.22F; pitch = 0.55F + r.nextFloat() * 0.15F;
        } else if (pool.equals("evZombie") || pool.equals("evSpider") || pool.equals("evHostile")
                || pool.equals("evWitch") || pool.equals("evPhantom")) {
            s = ModSounds.WHISTLE.get(); vol = 0.3F; pitch = 0.65F + r.nextFloat() * 0.15F;
        } else if (pool.equals("evBurn") || pool.equals("evFall") || pool.equals("evDrown") || pool.equals("evLowHealth")) {
            s = ModSounds.IDLE.get(); vol = 0.5F; pitch = 1.25F + r.nextFloat() * 0.2F;
        } else if (pool.equals("evSunset") || pool.equals("evSunrise")) {
            s = ModSounds.WHISTLE.get(); vol = 0.22F; pitch = 1.15F;
        } else if (pool.equals("evCave") || pool.equals("evDeep")
                || pool.equals("evNether") || pool.equals("evAbyss") || pool.startsWith("jeal")) {
            s = ModSounds.BREATH.get(); vol = 0.45F; pitch = 0.75F;
        } else {
            return;
        }
        p.playNotifySound(s, SoundSource.NEUTRAL, vol, clamp(pitch));
    }

    /** Un golpecito suave para abrazos, regalos y cosas asi. */
    public static void soft(ServerPlayer p, float pitch) {
        if (!Config.SPEECH_SOUNDS.get() || p == null || p.hasDisconnected()) return;
        p.playNotifySound(SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.NEUTRAL, 0.35F, clamp(pitch));
    }

    private static float clamp(float v) {
        return Math.max(0.5F, Math.min(2.0F, v));
    }
}
