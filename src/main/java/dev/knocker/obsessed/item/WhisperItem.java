package dev.knocker.obsessed.item;

import dev.knocker.obsessed.logic.MenuActions;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;

/** The Whisper: use it anywhere to talk to the Knocker. */
public class WhisperItem extends Item {
    public WhisperItem(Properties properties) {
        super(properties);
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (!level.isClientSide && player instanceof ServerPlayer sp) {
            MenuActions.openMenu(sp, 0);
        }
        return InteractionResultHolder.sidedSuccess(stack, level.isClientSide());
    }
}
