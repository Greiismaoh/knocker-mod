package dev.knocker.obsessed.logic;

import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;

/** Knocker speech helpers. */
public final class Say {
    private static final String PREFIX = "\u00a78[ The Knocker ]  ";
    private static final int PAUSE_TICKS = 45;

    private Say() {}

    public static void say(ServerPlayer player, String message, int tier, int delayTicks) {
        String line = Lang.t(message).replace("{name}", player.getGameProfile().getName());
        Component c = Component.literal(Lang.t(PREFIX) + BondManager.color(tier) + line);
        if (delayTicks <= 0) {
            player.sendSystemMessage(c);
        } else {
            Scheduler.later(delayTicks, () -> {
                if (!player.hasDisconnected()) player.sendSystemMessage(c);
            });
        }
    }

    /** Says every line of an entry, one after the other. */
    public static void sayEntry(ServerPlayer player, String[] lines, int tier) {
        for (int i = 0; i < lines.length; i++) {
            say(player, lines[i], tier, i * PAUSE_TICKS);
        }
    }

    /** Romance lines are shown in pink. */
    public static void love(ServerPlayer player, String[] lines) {
        for (int i = 0; i < lines.length; i++) {
            String line = Lang.t(lines[i]).replace("{name}", player.getGameProfile().getName());
            Component c = Component.literal(Lang.t(PREFIX) + "\u00a7d" + line);
            int delay = i * PAUSE_TICKS;
            if (delay <= 0) {
                player.sendSystemMessage(c);
            } else {
                Scheduler.later(delay, () -> {
                    if (!player.hasDisconnected()) player.sendSystemMessage(c);
                });
            }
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
