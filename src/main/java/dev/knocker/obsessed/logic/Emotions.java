package dev.knocker.obsessed.logic;

import dev.knocker.obsessed.entity.KnockerEntity;
import net.minecraft.server.level.ServerPlayer;

/**
 * Capa de emociones finas encima del animo que ya existia (RomanceManager: Calm / Happy / Angry / Sad).
 *
 * Cada jugador tiene una intensidad 0-100 que sube con "sobresaltos" (comerciar con aldeanos, dormir en su cama,
 * acariciar mascotas...) y baja sola con el tiempo (1 punto cada 3 s: 100 puntos = 5 minutos). La EMOCION que
 * resulta no depende solo de la intensidad sino tambien del vinculo, y asi escala:
 *
 *   Stranger : tension -> molestia
 *   Watched  : tension -> molestia -> celos
 *   Familiar : tristeza -> celos -> posesividad
 *   Obsessed : celos -> posesividad
 *
 * Los celos / la posesividad / la molestia se reflejan tambien en el animo viejo (ANGRY: el abrazo sale rojo y
 * no quiere que lo toquen), y la tristeza en SAD. Asi todo lo que ya existia (menu, abrazo, regalos) se entera.
 */
public final class Emotions {
    public enum Kind { CALM, TENSE, ANNOYED, SAD, JEALOUS, POSSESSIVE }

    /** Ticks que tarda en bajar un punto de intensidad. */
    private static final long TICKS_PER_POINT = 60L;
    /** Por debajo de esto se considera calmado. */
    private static final int NOTICEABLE = 15;

    /** bias: 0 = general, 1 = lo toma con tristeza (mascotas), 2 = territorial (camas). */
    public static final int BIAS_GENERAL = 0;
    public static final int BIAS_SORROW = 1;
    public static final int BIAS_TERRITORY = 2;

    private Emotions() {}

    /** Intensidad actual (0-100), ya con el paso del tiempo aplicado. */
    public static int level(ServerPlayer p) {
        long now = p.level().getGameTime();
        int base = (int) BondManager.getLong(p, "emo_lv", 0L);
        long at = BondManager.getLong(p, "emo_at", now);
        int lv = base - (int) Math.max(0L, (now - at) / TICKS_PER_POINT);
        return Math.max(0, Math.min(100, lv));
    }

    public static Kind kind(ServerPlayer p) {
        int lv = level(p);
        if (lv < NOTICEABLE) return Kind.CALM;
        return derive(BondManager.getTier(p), lv, (int) BondManager.getLong(p, "emo_bias", 0L));
    }

    private static Kind derive(int tier, int lv, int bias) {
        return switch (tier) {
            case 0 -> lv < 45 ? Kind.TENSE : Kind.ANNOYED;
            case 1 -> lv < 35 ? Kind.TENSE : (lv < 60 ? Kind.ANNOYED : Kind.JEALOUS);
            case 2 -> lv < 30 ? (bias == BIAS_TERRITORY ? Kind.ANNOYED : Kind.SAD)
                    : (lv < 65 ? Kind.JEALOUS : Kind.POSSESSIVE);
            default -> lv < 25 ? Kind.JEALOUS : Kind.POSSESSIVE;
        };
    }

    /** Sube la intensidad y devuelve la emocion resultante (ya aplicada al animo viejo). */
    public static Kind stir(ServerPlayer p, int amount, int bias) {
        long now = p.level().getGameTime();
        int lv = Math.min(100, level(p) + Math.max(0, amount));
        BondManager.setLong(p, "emo_lv", lv);
        BondManager.setLong(p, "emo_at", now);
        BondManager.setLong(p, "emo_bias", bias);
        Kind k = derive(BondManager.getTier(p), lv, bias);
        int ticks = (int) Math.max(1200L, lv * TICKS_PER_POINT);
        switch (k) {
            case ANNOYED, JEALOUS, POSSESSIVE -> RomanceManager.setMood(p, RomanceManager.ANGRY, ticks);
            case SAD -> RomanceManager.setMood(p, RomanceManager.SAD, ticks);
            default -> {
            }
        }
        return k;
    }

    /** Baja la intensidad (un regalo, una caricia...). */
    public static void soothe(ServerPlayer p, int amount) {
        int lv = level(p);
        if (lv <= 0) return;
        BondManager.setLong(p, "emo_lv", Math.max(0, lv - amount));
        BondManager.setLong(p, "emo_at", p.level().getGameTime());
    }

    /** Sufijo del nombre de los pools por emocion: wakeEmo + Jealous, emoFollow + Jealous... */
    public static String suffix(Kind k) {
        return switch (k) {
            case TENSE -> "Tense";
            case ANNOYED -> "Annoyed";
            case SAD -> "Sad";
            case JEALOUS -> "Jealous";
            case POSSESSIVE -> "Possessive";
            default -> "Calm";
        };
    }

    /**
     * Un rato despues de una emocion fuerte suelta una linea mas (la del tono de ese momento) si todavia sigue
     * alterado: "soltar lineas posesivas / celosas" sin que sea un solo comentario seco.
     */
    public static void followUp(KnockerEntity k, ServerPlayer p, int delayTicks) {
        Scheduler.later(delayTicks, () -> {
            if (p.hasDisconnected() || !k.isAlive() || k.isRemoved()) return;
            Kind now = kind(p);
            if (now == Kind.CALM || level(p) < 25) return;
            Reactions.fire(k, p, "emoFollow" + suffix(now), 1800L, 0, KnockerEntity.ANIM_NONE, 24.0D, true, null);
        });
    }
}
