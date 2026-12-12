package dev.knocker.obsessed.network;

import dev.knocker.obsessed.client.ClientHooks;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

/** Servidor -> cliente: una linea del Knocker para mostrar en pantalla (subtitulo gris). */
public class SubtitlePacket {
    private final String text;
    private final int rgb;
    private final int ticks;

    public SubtitlePacket(String text, int rgb, int ticks) {
        this.text = text;
        this.rgb = rgb;
        this.ticks = ticks;
    }

    public static void encode(SubtitlePacket m, FriendlyByteBuf buf) {
        buf.writeUtf(m.text, 512);
        buf.writeInt(m.rgb);
        buf.writeVarInt(m.ticks);
    }

    public static SubtitlePacket decode(FriendlyByteBuf buf) {
        return new SubtitlePacket(buf.readUtf(512), buf.readInt(), buf.readVarInt());
    }

    public static void handle(SubtitlePacket m, Supplier<NetworkEvent.Context> ctx) {
        NetworkEvent.Context c = ctx.get();
        c.enqueueWork(() -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT,
                () -> () -> ClientHooks.subtitle(m.text, m.rgb, m.ticks)));
        c.setPacketHandled(true);
    }
}
