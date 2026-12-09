package dev.knocker.obsessed.network;

import dev.knocker.obsessed.logic.MenuActions;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

/** Client -> server: a menu button was pressed ("cat:<category>", "bond", "toggleCombat"). */
public class ActionPacket {
    private final String action;

    public ActionPacket(String action) {
        this.action = action;
    }

    public static void encode(ActionPacket msg, FriendlyByteBuf buf) {
        buf.writeUtf(msg.action, 64);
    }

    public static ActionPacket decode(FriendlyByteBuf buf) {
        return new ActionPacket(buf.readUtf(64));
    }

    public static void handle(ActionPacket msg, Supplier<NetworkEvent.Context> ctx) {
        NetworkEvent.Context c = ctx.get();
        ServerPlayer sender = c.getSender();
        c.enqueueWork(() -> {
            if (sender != null) MenuActions.handleAction(sender, msg.action);
        });
        c.setPacketHandled(true);
    }
}
