package dev.knocker.obsessed.logic;

import dev.knocker.obsessed.entity.KnockerEntity;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;

import java.util.ArrayList;
import java.util.List;

/**
 * "Memoria y contexto" para la charla por chat. En vez de una sola lista plana por categoria:
 *  - variantes por situacion: para la categoria "hello" busca "hello_night", "hello_rain", "hello_cave"...
 *    y usa la que corresponda a lo que esta pasando (si existe);
 *  - muletillas: despues de la respuesta puede soltar un remate corto ("tag_night", "tag_rain"...), asi una
 *    misma frase base se siente distinta segun el momento.
 */
public final class ContextTalk {
    private static final float VARIANT_CHANCE = 0.65F;
    private static final float TAG_CHANCE = 0.35F;

    private ContextTalk() {}

    /** Situaciones activas ahora mismo, de la mas importante a la menos. */
    public static List<String> contexts(ServerPlayer p) {
        List<String> out = new ArrayList<>(4);
        if (!(p.level() instanceof ServerLevel sl)) return out;
        long now = sl.getGameTime();
        if (now - BondManager.getLong(p, "death_last", -1_000_000L) < 6000L) out.add("died");
        if (p.getHealth() <= 8.0F) out.add("hurt");
        boolean cave = p.getY() < 56.0D && !sl.canSeeSky(p.blockPosition());
        if (cave) out.add("cave");
        if (sl.isRainingAt(p.blockPosition()) || (sl.isRaining() && !cave)) out.add("rain");
        if (!sl.isDay()) out.add("night");
        KnockerEntity k = KnockerEntity.findAny(p.server);
        if (k != null && k.level() == p.level() && k.distanceTo(p) < 3.5F) out.add("close");
        return out;
    }

    /** The pool to answer with: a situational variant of the category if there is one, else the category. */
    public static String variant(ServerPlayer p, String category, RandomSource rnd) {
        for (String ctx : contexts(p)) {
            String v = category + "_" + ctx;
            if (Dialogue.has(v) && rnd.nextFloat() < VARIANT_CHANCE) return v;
        }
        return category;
    }

    /** A short trailing remark that fits the moment, or null. */
    public static String[] tag(ServerPlayer p, int tier, RandomSource rnd) {
        if (rnd.nextFloat() >= TAG_CHANCE) return null;
        List<String> ctx = contexts(p);
        if (!ctx.isEmpty()) {
            String c = ctx.get(rnd.nextInt(ctx.size()));
            String[] line = Dialogue.pickOrNull("tag_" + c, tier, rnd);
            if (line != null) return line;
        }
        return Dialogue.pickOrNull("tag_any", tier, rnd);
    }
}
