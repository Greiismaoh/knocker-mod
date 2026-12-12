package dev.knocker.obsessed.client;

import com.mojang.blaze3d.systems.RenderSystem;
import dev.knocker.obsessed.ObsessedKnockerMod;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RegisterGuiOverlaysEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * Efecto cinematico de emocion: SOLO los bordes de la pantalla (vineta con textura de humo) en el color
 * de la emocion, una vineta oscura debajo y dos barras de cine finas. Late con los "lub-dub" del abrazo.
 */
@Mod.EventBusSubscriber(modid = ObsessedKnockerMod.MODID, value = Dist.CLIENT)
public final class ScreenTint {
    private static final ResourceLocation VIGNETTE =
            new ResourceLocation(ObsessedKnockerMod.MODID, "textures/gui/emotion_vignette.png");
    private static final int TEX = 512;
    /** Ticks (desde el inicio del efecto) en los que late el corazon: lub-dub, lub-dub. */
    private static final int[] BEATS = {34, 40, 68, 74};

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

    /** 0..1 segun el momento del efecto (suavizado). */
    private static float strength(float partial) {
        float t = age + partial;
        float s;
        if (t < fadeIn) s = t / fadeIn;
        else if (t < fadeIn + hold) s = 1.0F;
        else s = Mth.clamp(1.0F - (t - fadeIn - hold) / fadeOut, 0.0F, 1.0F);
        return s * s * (3.0F - 2.0F * s);
    }

    /** Pequeno latido extra de la vineta en cada golpe del corazon. */
    private static float pulse(float partial) {
        float t = age + partial;
        float best = 0.0F;
        for (int b : BEATS) {
            float d = t - b;
            if (d >= 0 && d < 7) best = Math.max(best, 1.0F - d / 7.0F);
        }
        return best;
    }

    /** Se registra desde ClientSetup (bus del mod). */
    public static void register(RegisterGuiOverlaysEvent event) {
        event.registerAboveAll("emotion_tint", (gui, g, partialTick, w, h) -> {
            if (age < 0) return;
            float s = strength(partialTick);
            if (s <= 0.001F) return;
            float beat = pulse(partialTick);
            RenderSystem.enableBlend();
            RenderSystem.defaultBlendFunc();
            // 1) vineta oscura (cine) debajo
            vignette(g, w, h, 0.0F, 0.0F, 0.0F, Mth.clamp(vignette * s * (1.0F + 0.25F * beat), 0.0F, 1.0F));
            // 2) vineta con el color de la emocion, con textura de humo
            float r = ((rgb >> 16) & 255) / 255.0F, gr = ((rgb >> 8) & 255) / 255.0F, b = (rgb & 255) / 255.0F;
            vignette(g, w, h, r, gr, b, Mth.clamp(maxAlpha * s * (1.0F + 0.18F * beat), 0.0F, 1.0F));
            // 3) barras de cine finas arriba y abajo
            int bar = (int) (h * 0.07F * s);
            if (bar > 0) {
                int c = 0xFF000000;
                g.fill(0, 0, w, bar, c);
                g.fill(0, h - bar, w, h, c);
            }
            RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, 1.0F);
            RenderSystem.disableBlend();
        });
    }

    private static void vignette(GuiGraphics g, int w, int h, float r, float gr, float b, float a) {
        if (a <= 0.003F) return;
        RenderSystem.setShaderColor(r, gr, b, a);
        g.blit(VIGNETTE, 0, 0, w, h, 0.0F, 0.0F, TEX, TEX, TEX, TEX);
    }
}
