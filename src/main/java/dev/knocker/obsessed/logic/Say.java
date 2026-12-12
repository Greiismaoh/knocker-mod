package dev.knocker.obsessed.logic;

import dev.knocker.obsessed.Config;
import dev.knocker.obsessed.network.ModNetwork;
import dev.knocker.obsessed.network.SubtitlePacket;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;

/**
 * Todo lo que dice el Knocker pasa por aqui. Por defecto se muestra EN PANTALLA como subtitulo gris
 * (ver client/KnockerSubtitles); con "subtitles = false" vuelve al chat de siempre, y con
 * "subtitlesAlsoInChat = true" se escribe en los dos sitios.
 */
public final class Say {
    private static final String PREFIX = "\u00a78[ The Knocker ]  ";
    private static final int[] TIER_RGB = {0xAAAAAA, 0xFFAA00, 0xFF55FF, 0xAA0000};
    private static final int LOVE_RGB = 0xFF77C8;

    private Say() {}

    private static String fill(ServerPlayer player, String message) {
        return Lang.t(message).replace("{name}", player.getGameProfile().getName());
    }

    /** Pausa antes de la siguiente frase de una misma entrada: depende de lo larga que fue (como si respirara). */
    private static int pauseAfter(String line) {
        return Math.max(55, Math.min(150, 35 + line.length() * 2));
    }

    /** Cuanto tiempo se queda la frase en pantalla: depende de lo larga que sea. */
    private static int showTicks(String line) {
        return Math.max(70, Math.min(220, 50 + line.length() * 3));
    }

    private static void deliver(ServerPlayer player, String line, int tier, boolean love) {
        if (player.hasDisconnected()) return;
        boolean onScreen = Config.SUBTITLES.get();
        if (onScreen) {
            int rgb = love ? LOVE_RGB : TIER_RGB[Math.max(0, Math.min(3, tier))];
            ModNetwork.sendTo(player, new SubtitlePacket(line, rgb, showTicks(line)));
        }
        if (!onScreen || Config.SUBTITLES_ALSO_IN_CHAT.get()) {
            String color = love ? "\u00a7d" : BondManager.color(tier);
            player.sendSystemMessage(Component.literal(Lang.t(PREFIX) + color + line));
        }
        KnockerSounds.speak(player, tier, love, line);
    }

    private static void later(ServerPlayer player, int delayTicks, Runnable r) {
        if (delayTicks <= 0) r.run();
        else Scheduler.later(delayTicks, () -> {
            if (!player.hasDisconnected()) r.run();
        });
    }

    public static void say(ServerPlayer player, String message, int tier, int delayTicks) {
        String line = fill(player, message);
        later(player, delayTicks, () -> deliver(player, line, tier, false));
    }

    /** Says every line of an entry, one after the other. */
    public static void sayEntry(ServerPlayer player, String[] lines, int tier) {
        sayEntryAfter(player, lines, tier, 0);
    }

    /** Same, but the first line waits 'startDelay' ticks (used for the trailing remark after an answer). */
    public static void sayEntryAfter(ServerPlayer player, String[] lines, int tier, int startDelay) {
        int at = startDelay;
        for (String raw : lines) {
            String line = fill(player, raw);
            later(player, at, () -> deliver(player, line, tier, false));
            at += pauseAfter(line);
        }
    }

    /** Ticks an entry takes to be said in full (to chain something after it). */
    public static int entryDuration(String[] lines) {
        int total = 0;
        for (String l : lines) total += pauseAfter(l);
        return total;
    }

    /** Romance lines are shown in pink. */
    public static void love(ServerPlayer player, String[] lines) {
        int at = 0;
        for (String raw : lines) {
            String line = fill(player, raw);
            later(player, at, () -> deliver(player, line, 2, true));
            at += pauseAfter(line);
        }
    }

    public static void respond(ServerPlayer player, String pool, int tier, int gain, RandomSource rnd) {
        sayEntry(player, Dialogue.pick(pool, tier, rnd), tier);
        if (gain > 0) BondManager.addBond(player, gain);
    }

    public static void threat(ServerPlayer player, int tier, RandomSource rnd) {
        say(player, Dialogue.pick("threats", tier, rnd)[0], tier, 0);
    }
}
