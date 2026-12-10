package dev.knocker.obsessed.network;

import dev.knocker.obsessed.client.ClientHooks;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

/** Server -> client: open the Knocker menu on a given page (0..3 = talk pages, 4 = Event, 5 = Bond, 6 = Romance). */
public class OpenMenuPacket {
    private final int page;
    private final int bond;
    private final boolean pacifist;
    private final int affection;
    private final int romanceState;
    private final int mood;

    public OpenMenuPacket(int page, int bond, boolean pacifist, int affection, int romanceState, int mood) {
        this.page = page;
        this.bond = bond;
        this.pacifist = pacifist;
        this.affection = affection;
        this.romanceState = romanceState;
        this.mood = mood;
    }

    public static void encode(OpenMenuPacket msg, FriendlyByteBuf buf) {
        buf.writeVarInt(msg.page);
        buf.writeVarInt(msg.bond);
        buf.writeBoolean(msg.pacifist);
        buf.writeVarInt(msg.affection);
        buf.writeVarInt(msg.romanceState);
        buf.writeVarInt(msg.mood);
    }

    public static OpenMenuPacket decode(FriendlyByteBuf buf) {
        return new OpenMenuPacket(buf.readVarInt(), buf.readVarInt(), buf.readBoolean(), buf.readVarInt(), buf.readVarInt(), buf.readVarInt());
    }

    public static void handle(OpenMenuPacket msg, Supplier<NetworkEvent.Context> ctx) {
        NetworkEvent.Context c = ctx.get();
        c.enqueueWork(() -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT,
                () -> () -> ClientHooks.openMenu(msg.page, msg.bond, msg.pacifist, msg.affection, msg.romanceState, msg.mood)));
        c.setPacketHandled(true);
    }
}
