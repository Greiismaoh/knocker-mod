package dev.knocker.obsessed.network;

import dev.knocker.obsessed.client.ClientHooks;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

/** Server -> client: tiñe / oscurece la pantalla (efecto emocional del abrazo). */
public class TintPacket {
    private final int rgb;
    private final float maxAlpha;
    private final float vignette;
    private final int fadeIn;
    private final int hold;
    private final int fadeOut;

    public TintPacket(int rgb, float maxAlpha, float vignette, int fadeIn, int hold, int fadeOut) {
        this.rgb = rgb;
        this.maxAlpha = maxAlpha;
        this.vignette = vignette;
        this.fadeIn = fadeIn;
        this.hold = hold;
        this.fadeOut = fadeOut;
    }

    public static void encode(TintPacket m, FriendlyByteBuf buf) {
        buf.writeInt(m.rgb);
        buf.writeFloat(m.maxAlpha);
        buf.writeFloat(m.vignette);
        buf.writeVarInt(m.fadeIn);
        buf.writeVarInt(m.hold);
        buf.writeVarInt(m.fadeOut);
    }

    public static TintPacket decode(FriendlyByteBuf buf) {
        return new TintPacket(buf.readInt(), buf.readFloat(), buf.readFloat(),
                buf.readVarInt(), buf.readVarInt(), buf.readVarInt());
    }

    public static void handle(TintPacket m, Supplier<NetworkEvent.Context> ctx) {
        NetworkEvent.Context c = ctx.get();
        c.enqueueWork(() -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT,
                () -> () -> ClientHooks.tint(m.rgb, m.maxAlpha, m.vignette, m.fadeIn, m.hold, m.fadeOut)));
        c.setPacketHandled(true);
    }
}
