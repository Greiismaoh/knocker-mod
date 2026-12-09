package dev.knocker.obsessed.client;

import dev.knocker.obsessed.ObsessedKnockerMod;
import net.minecraft.util.RandomSource;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ViewportEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

@Mod.EventBusSubscriber(modid = ObsessedKnockerMod.MODID, value = Dist.CLIENT)
public final class CameraShake {
    private static final RandomSource RANDOM = RandomSource.create();
    private static int total = 0;
    private static int remaining = 0;
    private static float intensity = 0;

    private CameraShake() {}

    public static void start(int ticks, float power) {
        total = Math.max(1, ticks);
        remaining = total;
        intensity = power;
    }

    @SubscribeEvent
    public static void onClientTick(TickEvent.ClientTickEvent event) {
        if (event.phase == TickEvent.Phase.END && remaining > 0) remaining--;
    }

    @SubscribeEvent
    public static void onCameraAngles(ViewportEvent.ComputeCameraAngles event) {
        if (remaining <= 0) return;
        float falloff = intensity * (remaining / (float) total);
        event.setYaw(event.getYaw() + (RANDOM.nextFloat() - 0.5F) * 6.0F * falloff);
        event.setPitch(event.getPitch() + (RANDOM.nextFloat() - 0.5F) * 6.0F * falloff);
        event.setRoll(event.getRoll() + (RANDOM.nextFloat() - 0.5F) * 8.0F * falloff);
    }
}
