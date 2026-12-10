package dev.knocker.obsessed.client;

import net.minecraft.client.Minecraft;

/** Only ever called through DistExecutor on the physical client. */
public final class ClientHooks {
    private ClientHooks() {}

    public static void openMenu(int page, int bond, boolean pacifist, int affection, int romanceState, int mood) {
        int index = Math.max(0, Math.min(KnockerMenuScreen.Page.values().length - 1, page));
        Minecraft.getInstance().setScreen(new KnockerMenuScreen(KnockerMenuScreen.Page.values()[index], bond, pacifist, affection, romanceState, mood));
    }

    public static void shake(int ticks, float intensity) {
        CameraShake.start(ticks, intensity);
    }
}
