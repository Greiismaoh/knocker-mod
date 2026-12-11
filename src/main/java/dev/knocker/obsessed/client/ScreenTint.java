package dev.knocker.obsessed.client;

import dev.knocker.obsessed.ObsessedKnockerMod;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.util.Mth;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RegisterGuiOverlaysEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/** Capa de color sobre la pantalla: sube, se mantiene y baja. Se usa en los abrazos. */
@Mod.EventBusSubscriber(modid = ObsessedKnockerMod.MODID, value = Dist.CLIENT)
public final class ScreenTint {
    private static int rgb, fadeIn, hold, fadeOut, age = -1;
    private static float maxAlpha, vignette;

    private ScreenTint() {}

    public static void start(int color, float alpha, float vig, int in, int keep, int out) {
        rgb = color & 0xFFFFFF;
        maxAlpha = alpha;
        vignette = vig;
        fadeIn = Math.max(1, in);
        hold = Math.max(0, keep);
        fadeOut = Math.max(1, out);
        age = 0;
    }

    @SubscribeEvent
    public static void onClientTick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END || age < 0) return;
        age++;
        if (age > fadeIn + hold + fadeOut) age = -1;
    }

    /** 0..1 segun el momento del efecto. */
    private static float strength(float partial) {
        float t = age + partial;
        if (t < fadeIn) return t / fadeIn;
        if (t < fadeIn + hold) return 1.0F;
        return Mth.clamp(1.0F - (t - fadeIn - hold) / fadeOut, 0.0F, 1.0F);
    }

    /** Se registra desde ClientSetup (bus del mod). */
    public static void register(RegisterGuiOverlaysEvent event) {
        event.registerAboveAll("emotion_tint", (gui, g, partialTick, w, h) -> {
            if (age < 0) return;
            float s = strength(partialTick);
            int a = (int) (Mth.clamp(maxAlpha * s, 0, 1) * 255);
            if (a > 0) g.fill(0, 0, w, h, (a << 24) | rgb);
            // vineta oscura en los bordes
            int va = (int) (Mth.clamp(vignette * s, 0, 1) * 255);
            if (va > 0) edges(g, w, h, va);
        });
    }

    private static void edges(GuiGraphics g, int w, int h, int alpha) {
        int dark = alpha << 24;
        int clear = 0;
        int bx = w / 4, by = h / 4;
        g.fillGradient(0, 0, w, by, dark, clear);
        g.fillGradient(0, h - by, w, h, clear, dark);
        // laterales (degradado horizontal aproximado con franjas)
        int steps = 12;
        for (int i = 0; i < steps; i++) {
            int a = (int) (alpha * (1.0F - i / (float) steps) * 0.6F);
            int c = a << 24;
            int x0 = bx * i / steps, x1 = bx * (i + 1) / steps;
            g.fill(x0, 0, x1, h, c);
            g.fill(w - x1, 0, w - x0, h, c);
        }
    }
}
