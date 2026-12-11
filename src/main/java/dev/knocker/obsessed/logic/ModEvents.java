package dev.knocker.obsessed.logic;

import dev.knocker.obsessed.Config;
import dev.knocker.obsessed.ObsessedKnockerMod;
import dev.knocker.obsessed.registry.ModItems;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.event.RegisterCommandsEvent;
import net.minecraftforge.event.ServerChatEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.event.entity.living.LivingHurtEvent;
import dev.knocker.obsessed.entity.KnockerEntity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.entity.animal.Animal;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/** Forge-bus (gameplay) events. */
@Mod.EventBusSubscriber(modid = ObsessedKnockerMod.MODID)
public final class ModEvents {
    private ModEvents() {}

    @SubscribeEvent
    public static void onRegisterCommands(RegisterCommandsEvent event) {
        BondCommand.register(event.getDispatcher());
    }

    @SubscribeEvent
    public static void onChat(ServerChatEvent event) {
        String msg = event.getRawText().trim();
        if (!msg.startsWith(".bond")) {
            if (Config.CHAT_REPLIES.get()) {
                ServerPlayer talker = event.getPlayer();
                talker.server.execute(() -> ChatTalk.onChat(talker, msg));
            }
            return;
        }
        event.setCanceled(true);
        ServerPlayer player = event.getPlayer();
        player.server.execute(() -> BondCommand.handleChat(player, msg));
    }

    @SubscribeEvent
    public static void onLogin(PlayerEvent.PlayerLoggedInEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) return;
        // Same retries as the original: some clients are slow to initialise the inventory.
        for (int delay : new int[]{1, 5, 20, 60, 100}) {
            Scheduler.later(delay, () -> giveWhisper(player));
        }
    }

    @SubscribeEvent
    public static void onPlayerTick(TickEvent.PlayerTickEvent event) {
        if (event.phase != TickEvent.Phase.END) return;
        if (event.player instanceof ServerPlayer player && player.tickCount % 200 == 0) {
            giveWhisper(player);
            RomanceManager.tickDecay(player);
        }
    }

    /** When the player attacks a hostile mob, nearby Knockers assist that exact target. */
    @SubscribeEvent
    public static void onLivingHurt(LivingHurtEvent event) {
        if (!(event.getSource().getEntity() instanceof ServerPlayer player)) return;
        LivingEntity target = event.getEntity();
        if (player.level().isClientSide) return;
        AABB area = player.getBoundingBox().inflate(18.0D);
        for (KnockerEntity knocker : player.serverLevel().getEntitiesOfClass(KnockerEntity.class, area,
                k -> k.isAlive() && !k.isRemoved())) {
            knocker.assistPlayerAttack(player, target);
        }
    }

    @SubscribeEvent
    public static void onLivingDeath(LivingDeathEvent event) {
        if (event.getEntity() instanceof Animal && event.getSource().getEntity() instanceof ServerPlayer killer) {
            RomanceManager.onAnimalKilled(killer);
        }
    }

    @SubscribeEvent
    public static void onClone(PlayerEvent.Clone event) {
        BondManager.copy(event.getOriginal(), event.getEntity());
    }

    private static void giveWhisper(ServerPlayer player) {
        if (!Config.GIVE_WHISPER.get() || !player.isAlive() || player.hasDisconnected()) return;
        if (player.getInventory().countItem(ModItems.WHISPER.get()) > 0) return;
        ItemStack stack = new ItemStack(ModItems.WHISPER.get());
        if (!player.getInventory().add(stack)) {
            player.drop(stack, false);
        }
    }
}
