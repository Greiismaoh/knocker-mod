package dev.knocker.obsessed.client;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.PoseStack;
import dev.knocker.obsessed.Config;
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
 * fondo oscuro muy suave, cerca de la barra de objetos. Tamano y altura se ajustan en el .toml
 * (subtitleScale, subtitleLift). Ya no hay barras negras al hablar: las barras de cine solo existen en el abrazo
 * (client/ScreenTint).
 */
@Mod.EventBusSubscriber(modid = ObsessedKnockerMod.MODID, value = Dist.CLIENT)
public final class KnockerSubtitles {
    /** Como mucho dos frases apiladas, para que no suban hasta la mitad de la pantalla. */
    private static final int MAX_LINES = 2;
    private static final int FADE_IN = 8;
    private static final int FADE_OUT = 18;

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

    private KnockerSubtitles() {}

    /** Llamado desde el paquete del servidor (hilo del cliente). */
    public static void push(String text, int rgb, int ticks) {
        String clean = ChatFormatting.stripFormatting(text);
        if (clean == null || clean.isBlank()) return;
        synchronized (LINES) {
            LINES.add(new Line(clean, rgb & 0xFFFFFF, Math.max(40, ticks)));
            while (LINES.size() > MAX_LINES) LINES.remove(0);
        }
    }

    @SubscribeEvent
    public static void onClientTick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) return;
        synchronized (LINES) {
            LINES.removeIf(l -> ++l.age > l.life);
        }
    }

    /** Se registra desde ClientSetup (bus del mod). */
    public static void register(RegisterGuiOverlaysEvent event) {
        event.registerAboveAll("knocker_subtitles", (gui, g, partialTick, w, h) -> {
            List<Line> snapshot;
            synchronized (LINES) {
                if (LINES.isEmpty()) return;
                snapshot = new ArrayList<>(LINES);
            }
            draw(g, w, h, partialTick, snapshot);
        });
    }

    private static float scale() {
        try {
            return (float) Mth.clamp(Config.SUBTITLE_SCALE.get().doubleValue(), 0.5D, 1.5D);
        } catch (Exception e) {
            return 0.8F;
        }
    }

    private static int lift() {
        try {
            return Config.SUBTITLE_LIFT.get();
        } catch (Exception e) {
            return 62;
        }
    }

    private static void draw(GuiGraphics g, int w, int h, float partial, List<Line> lines) {
        Font font = Minecraft.getInstance().font;
        float s = scale();
        // el texto se maqueta en "espacio de texto" y se escala al dibujar: el ancho de ajuste crece con 1/s
        int maxWidth = Math.max(80, (int) (Math.min(w - 40, 300) / s));
        int lineH = font.lineHeight + 1;
        float y = h - lift(); // borde inferior de la pila, en pixeles de pantalla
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
            float top = y - boxH * s + (1.0F - in) * 4.0F; // sube un poquito al aparecer

            PoseStack pose = g.pose();
            pose.pushPose();
            pose.translate(w / 2.0F, top, 0.0F);
            pose.scale(s, s, 1.0F);

            // fondo muy suave
            int bg = Mth.clamp((int) (255 * 0.34F * alpha), 0, 255);
            g.fill(-boxW / 2, 0, -boxW / 2 + boxW, boxH, bg << 24);

            // texto gris (un toque del color del vinculo) y semitransparente
            int gray = mix(0xBDBDBD, l.rgb, 0.22F);
            int ta = Mth.clamp((int) (255 * 0.86F * alpha), 0, 255);
            int color = (ta << 24) | gray;
            int ty = 3;
            for (FormattedCharSequence r : rows) {
                g.drawString(font, r, -font.width(r) / 2, ty, color, false);
                ty += lineH;
            }
            pose.popPose();
            y = top - 3.0F * s;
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
