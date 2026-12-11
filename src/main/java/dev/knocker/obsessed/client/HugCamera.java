package dev.knocker.obsessed.client;

import dev.knocker.obsessed.ObsessedKnockerMod;
import net.minecraft.util.Mth;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ViewportEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * Camara del abrazo: se acerca un poco (menos FOV) y se balancea suavemente siguiendo el abrazo:
 * al abrir los brazos sube un poco, al cerrarlos se inclina hacia adelante, mientras se abrazan
 * se mece despacio y al soltar vuelve a su sitio.
 */
@Mod.EventBusSubscriber(modid = ObsessedKnockerMod.MODID, value = Dist.CLIENT)
public final class HugCamera {
    private static int total = 0;
    private static int age = -1;

    private HugCamera() {}

    public static void start(int ticks) {
        total = Math.max(20, ticks);
        age = 0;
    }

    @SubscribeEvent
    public static void onClientTick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END || age < 0) return;
        if (++age > total) age = -1;
    }

    /** 0..1: sube al inicio y baja al final. */
    private static float envelope(float t) {
        float p = t / total;
        float in = Mth.clamp(p / 0.18F, 0.0F, 1.0F);
        float out = Mth.clamp((1.0F - p) / 0.22F, 0.0F, 1.0F);
        float e = Math.min(in, out);
        return e * e * (3.0F - 2.0F * e); // smoothstep
    }

    @SubscribeEvent
    public static void onCameraAngles(ViewportEvent.ComputeCameraAngles event) {
        if (age < 0) return;
        float t = age + (float) event.getPartialTick();
        float p = t / total;
        float e = envelope(t);
        // abrir brazos (0-0.14): mira un poco hacia arriba; cerrar (0.14-0.3): se inclina hacia adelante
        float lean = p < 0.14F ? -2.0F * (p / 0.14F) : Mth.lerp(Mth.clamp((p - 0.14F) / 0.16F, 0, 1), -2.0F, 3.5F);
        float sway = Mth.sin(p * 6.2831855F * 1.25F);
        float sway2 = Mth.sin(p * 6.2831855F * 0.8F + 1.0F);
        event.setPitch(event.getPitch() + lean * e);
        event.setYaw(event.getYaw() + 3.2F * sway * e);
        event.setRoll(event.getRoll() + 2.2F * sway2 * e);
    }

    @SubscribeEvent
    public static void onFov(ViewportEvent.ComputeFov event) {
        if (age < 0) return;
        float e = envelope(age + (float) event.getPartialTick());
        event.setFOV(event.getFOV() * (1.0F - 0.16F * e)); // un poco mas cerca
    }
}
