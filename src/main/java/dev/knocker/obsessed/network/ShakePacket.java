package dev.knocker.obsessed.network;

import dev.knocker.obsessed.client.ClientHooks;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

/** Server -> client: camera shake (replacement for Bedrock's /camerashake). */
public class ShakePacket {
    private final int ticks;
    private final float intensity;

    public ShakePacket(int ticks, float intensity) {
        this.ticks = ticks;
        this.intensity = intensity;
    }

    public static void encode(ShakePacket msg, FriendlyByteBuf buf) {
        buf.writeVarInt(msg.ticks);
        buf.writeFloat(msg.intensity);
    }

    public static ShakePacket decode(FriendlyByteBuf buf) {
        return new ShakePacket(buf.readVarInt(), buf.readFloat());
    }

    public static void handle(ShakePacket msg, Supplier<NetworkEvent.Context> ctx) {
        NetworkEvent.Context c = ctx.get();
        c.enqueueWork(() -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT,
                () -> () -> ClientHooks.shake(msg.ticks, msg.intensity)));
        c.setPacketHandled(true);
    }
}
