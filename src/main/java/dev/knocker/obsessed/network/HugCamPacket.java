package dev.knocker.obsessed.network;

import dev.knocker.obsessed.client.ClientHooks;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

/** Server -> client: movimiento de camara que sigue el abrazo (balanceo suave + acercamiento). */
public class HugCamPacket {
    private final int ticks;

    public HugCamPacket(int ticks) {
        this.ticks = ticks;
    }

    public static void encode(HugCamPacket m, FriendlyByteBuf buf) {
        buf.writeVarInt(m.ticks);
    }

    public static HugCamPacket decode(FriendlyByteBuf buf) {
        return new HugCamPacket(buf.readVarInt());
    }

    public static void handle(HugCamPacket m, Supplier<NetworkEvent.Context> ctx) {
        NetworkEvent.Context c = ctx.get();
        c.enqueueWork(() -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> ClientHooks.hugCamera(m.ticks)));
        c.setPacketHandled(true);
    }
}
