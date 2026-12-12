package dev.knocker.obsessed.client;

import com.mojang.blaze3d.systems.RenderSystem;
import dev.knocker.obsessed.ObsessedKnockerMod;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.Mth;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RegisterGuiOverlaysEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.ArrayList;
import java.util.List;

/**
 * Lo que dice el Knocker se ve EN PANTALLA (no en el chat): texto gris semitransparente, en cursiva, sobre un
 * fondo oscuro muy suave, justo encima de la barra de objetos. Mientras habla aparecen dos barras negras finas
 * arriba y abajo (efecto cinematografico). Las barras se dibujan DEBAJO del HUD, asi que nunca tapan la barra de
 * objetos, la vida ni el hambre.
 */
@Mod.EventBusSubscriber(modid = ObsessedKnockerMod.MODID, value = Dist.CLIENT)
public final class KnockerSubtitles {
    private static final int MAX_LINES = 3;
    private static final int FADE_IN = 8;
    private static final int FADE_OUT = 18;
    /** Las barras se quedan un momento despues de la ultima frase. */
    private static final int BAR_HOLD = 26;
    /** Alto de cada barra, como fraccion de la pantalla. Fino a proposito. */
    private static final float BAR_HEIGHT = 0.055F;
    private static final float BAR_ALPHA = 0.92F;

    private static final class Line {
        final String text;
        final int rgb;
        final int life;
        int age = 0;

        Line(String text, int rgb, int life) {
            this.text = text;
            this.rgb = rgb;
            this.life = life;
        }
    }

    private static final List<Line> LINES = new ArrayList<>();
    private static float bars = 0.0F;
    private static float barsPrev = 0.0F;
    private static int barHold = 0;

    private KnockerSubtitles() {}

    /** Llamado desde el paquete del servidor (hilo del cliente). */
    public static void push(String text, int rgb, int ticks, boolean wantBars) {
        String clean = ChatFormatting.stripFormatting(text);
        if (clean == null || clean.isBlank()) return;
        synchronized (LINES) {
            LINES.add(new Line(clean, rgb & 0xFFFFFF, Math.max(40, ticks)));
            while (LINES.size() > MAX_LINES) LINES.remove(0);
        }
        if (wantBars) barHold = BAR_HOLD + Math.max(40, ticks);
    }

    @SubscribeEvent
    public static void onClientTick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) return;
        synchronized (LINES) {
            LINES.removeIf(l -> ++l.age > l.life);
        }
        // las barras entran y salen con suavidad
        barsPrev = bars;
        boolean want = barHold > 0 && !Minecraft.getInstance().isPaused();
        if (barHold > 0) barHold--;
        float target = want ? 1.0F : 0.0F;
        float step = want ? 1.0F / 16.0F : 1.0F / 24.0F;
        if (bars < target) bars = Math.min(target, bars + step);
        else if (bars > target) bars = Math.max(target, bars - step);
    }

    /** Se registra desde ClientSetup (bus del mod). */
    public static void register(RegisterGuiOverlaysEvent event) {
        // barras: debajo de todo el HUD
        event.registerBelowAll("knocker_bars", (gui, g, partialTick, w, h) -> {
            float s = Mth.lerp(partialTick, barsPrev, bars);
            if (s <= 0.002F) return;
            s = s * s * (3.0F - 2.0F * s);
            int bar = Math.round(h * BAR_HEIGHT * s);
            if (bar <= 0) return;
            int a = Mth.clamp((int) (255 * BAR_ALPHA * Math.min(1.0F, s * 1.6F)), 0, 255);
            int c = a << 24;
            g.fill(0, 0, w, bar, c);
            g.fill(0, h - bar, w, h, c);
        });

        // texto: encima de todo, pero en una zona libre (sobre la barra de objetos)
        event.registerAboveAll("knocker_subtitles", (gui, g, partialTick, w, h) -> {
            List<Line> snapshot;
            synchronized (LINES) {
                if (LINES.isEmpty()) return;
                snapshot = new ArrayList<>(LINES);
            }
            draw(g, w, h, partialTick, snapshot);
        });
    }

    private static void draw(GuiGraphics g, int w, int h, float partial, List<Line> lines) {
        Font font = Minecraft.getInstance().font;
        int maxWidth = Math.min(w - 40, 300);
        int lineH = font.lineHeight + 1;
        int y = h - 94; // borde inferior de la pila
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();

        // la mas nueva va abajo; las viejas suben
        for (int i = lines.size() - 1; i >= 0; i--) {
            Line l = lines.get(i);
            float t = l.age + partial;
            float in = Mth.clamp(t / FADE_IN, 0.0F, 1.0F);
            float out = Mth.clamp((l.life - t) / FADE_OUT, 0.0F, 1.0F);
            float alpha = Math.min(in, out);
            alpha = alpha * alpha * (3.0F - 2.0F * alpha);
            if (alpha < 0.06F) continue;

            List<FormattedCharSequence> rows = font.split(Component.literal(l.text).withStyle(ChatFormatting.ITALIC), maxWidth);
            if (rows.isEmpty()) continue;
            int widest = 0;
            for (FormattedCharSequence r : rows) widest = Math.max(widest, font.width(r));
            int boxH = rows.size() * lineH + 6;
            int boxW = widest + 14;
            int top = y - boxH + Math.round((1.0F - in) * 4.0F); // sube un poquito al aparecer
            int left = (w - boxW) / 2;

            // fondo muy suave
            int bg = Mth.clamp((int) (255 * 0.34F * alpha), 0, 255);
            g.fill(left, top, left + boxW, top + boxH, bg << 24);

            // texto gris (un toque del color del vinculo) y semitransparente
            int gray = mix(0xBDBDBD, l.rgb, 0.22F);
            int ta = Mth.clamp((int) (255 * 0.86F * alpha), 0, 255);
            int color = (ta << 24) | gray;
            int ty = top + 3;
            for (FormattedCharSequence r : rows) {
                int tx = (w - font.width(r)) / 2;
                g.drawString(font, r, tx, ty, color, false);
                ty += lineH;
            }
            y = top - 3;
        }
        RenderSystem.disableBlend();
    }

    private static int mix(int base, int tint, float amount) {
        int r = Math.round(Mth.lerp(amount, (base >> 16) & 255, (tint >> 16) & 255));
        int gr = Math.round(Mth.lerp(amount, (base >> 8) & 255, (tint >> 8) & 255));
        int b = Math.round(Mth.lerp(amount, base & 255, tint & 255));
        return (r << 16) | (gr << 8) | b;
    }
}
