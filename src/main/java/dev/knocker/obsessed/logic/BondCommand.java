package dev.knocker.obsessed.logic;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.StringArgumentType;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;

/**
 * /bond            -> show your bond
 * /bond 300        -> set your bond to 300
 * /bond +50 | -50  -> add / subtract
 * The same syntax works in chat with a leading dot (".bond 300"), as in the Bedrock add-on.
 */
public final class BondCommand {
    private BondCommand() {}

    public static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
        dispatcher.register(Commands.literal("bond")
                .executes(ctx -> {
                    handle(ctx.getSource().getPlayerOrException(), null);
                    return 1;
                })
                .then(Commands.argument("value", StringArgumentType.word())
                        .executes(ctx -> {
                            handle(ctx.getSource().getPlayerOrException(), StringArgumentType.getString(ctx, "value"));
                            return 1;
                        })));

        // Operators can free the romance slot (e.g. if the partner never comes back).
        dispatcher.register(Commands.literal("knockerromance")
                .requires(src -> src.hasPermission(2))
                .then(Commands.literal("reset").executes(ctx -> {
                    RomanceManager.adminReset(ctx.getSource().getServer());
                    ctx.getSource().sendSuccess(() -> Component.literal("Knocker romance partner cleared."), true);
                    return 1;
                })));
    }

    public static void handleChat(ServerPlayer player, String message) {
        String[] parts = message.trim().split("\\s+");
        handle(player, parts.length > 1 ? parts[1] : null);
    }

    private static void handle(ServerPlayer player, String arg) {
        if (arg == null) {
            report(player, "Bond: ");
            return;
        }
        boolean relative = arg.startsWith("+") || arg.startsWith("-");
        int num;
        try {
            num = Integer.parseInt(arg.startsWith("+") ? arg.substring(1) : arg);
        } catch (NumberFormatException e) {
            player.sendSystemMessage(Component.literal("\u00a78[ The Knocker ]  \u00a7cUsage: /bond <value>  or  /bond +<amount>"));
            return;
        }
        if (relative) BondManager.addBond(player, num);
        else BondManager.setBond(player, num);
        report(player, "Bond set to ");
    }

    private static void report(ServerPlayer player, String prefix) {
        int bond = BondManager.getBond(player);
        int tier = BondManager.tierOf(bond);
        player.sendSystemMessage(Component.literal("\u00a78[ The Knocker ]  " + BondManager.color(tier)
                + prefix + bond + "/" + BondManager.MAX_BOND + " \u2014 " + BondManager.TIER_NAMES[tier]));
    }
}
