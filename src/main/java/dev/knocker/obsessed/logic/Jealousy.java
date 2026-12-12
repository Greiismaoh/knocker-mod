package dev.knocker.obsessed.logic;

import dev.knocker.obsessed.Config;
import dev.knocker.obsessed.ObsessedKnockerMod;
import dev.knocker.obsessed.entity.KnockerEntity;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.TamableAnimal;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.entity.animal.Cat;
import net.minecraft.world.entity.animal.Ocelot;
import net.minecraft.world.entity.animal.Wolf;
import net.minecraft.world.entity.animal.horse.AbstractHorse;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.entity.living.AnimalTameEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.event.entity.player.TradeWithVillagerEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import javax.annotation.Nullable;

/**
 * Celos. Los detonantes (tradear con aldeanos, dormir en la cama de un aldeano, encariñarse con una mascota)
 * alimentan el sistema de emociones (logic/Emotions): la intensidad sube con cada detonante, la emocion que sale
 * depende del vinculo, y el Knocker lo muestra con una linea, una postura (mirar fijo, quedarse cerca, apartarse)
 * y, un rato despues, una segunda linea del tono de ese momento.
 *
 * Respeta vinculo (el tono de cada pool cambia por nivel), cooldowns (uno para subir la emocion y otro para hablar)
 * y distancia: tiene que estar lo bastante cerca como para verlo. Tambien lo nota si es de dia y esta escondido
 * (habla, pero no se pone en postura).
 */
@Mod.EventBusSubscriber(modid = ObsessedKnockerMod.MODID)
public final class Jealousy {
    private Jealousy() {}

    /**
     * @param key     nombre del detonante (para su cooldown de emocion)
     * @param pool    linea a decir, o null si solo cambia la emocion (la linea ya la dijo quien llama)
     * @param source  de donde viene el detonante (el aldeano, la mascota, la cama): hacia alli mira
     * @param amount  cuanto sube la intensidad (se suma un extra por nivel de vinculo)
     * @param stirCd  ticks minimos entre dos subidas por este detonante
     * @param speakCd ticks minimos entre dos lineas de este pool
     */
    public static void trigger(ServerPlayer p, String key, @Nullable String pool, @Nullable Vec3 source, int amount,
                               int bias, long stirCd, long speakCd, double range) {
        if (!Config.JEALOUSY.get() || p.isSpectator() || !p.isAlive()) return;
        KnockerEntity k = KnockerEntity.findAny(p.server);
        if (k == null || !k.isAlive() || k.isRemoved() || k.level() != p.level() || k.distanceTo(p) > range) return;

        long now = p.level().getGameTime();
        if (now - BondManager.getLong(p, "jl_" + key, -1_000_000L) < stirCd) return;
        BondManager.setLong(p, "jl_" + key, now);

        int tier = BondManager.getTier(p);
        Emotions.Kind kind = Emotions.stir(p, amount + tier * 4, bias);
        if (pool != null) {
            Reactions.fire(k, p, pool, speakCd, 0, KnockerEntity.ANIM_NONE, range, true, source);
        }
        k.showEmotion(kind, source);
        Emotions.followUp(k, p, 220);
    }

    // --- tradear con aldeanos ----------------------------------------------------------------------

    @SubscribeEvent
    public static void onTrade(TradeWithVillagerEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer sp)) return;
        Vec3 where = event.getAbstractVillager().getEyePosition();
        trigger(sp, "trade", "jealTrade", where, 16, Emotions.BIAS_GENERAL, 600L, 3600L, 24.0D);
    }

    // --- mascotas / animales -------------------------------------------------------------------------

    @SubscribeEvent
    public static void onInteract(PlayerInteractEvent.EntityInteract event) {
        if (event.getLevel().isClientSide() || event.getHand() != InteractionHand.MAIN_HAND) return;
        if (!(event.getEntity() instanceof ServerPlayer sp)) return;
        Entity target = event.getTarget();
        ItemStack held = sp.getItemInHand(event.getHand());
        String pool = null;
        if (target instanceof TamableAnimal t) {
            boolean affection = (t.isTame() && t.isOwnedBy(sp)) || held.isEdible() || held.is(Items.BONE);
            if (affection) pool = petPool(target);
        } else if (target instanceof AbstractHorse h) {
            if (h.isTamed() || held.isEdible()) pool = "jealAnimal";
        } else if (target instanceof Animal a) {
            if (!held.isEmpty() && a.isFood(held)) pool = "jealAnimal";
        }
        if (pool == null) return;
        trigger(sp, "pet", pool, target.getEyePosition(), 14, Emotions.BIAS_SORROW, 900L, 3600L, 20.0D);
    }

    @SubscribeEvent
    public static void onTame(AnimalTameEvent event) {
        if (!(event.getTamer() instanceof ServerPlayer sp)) return;
        trigger(sp, "tame", petPool(event.getAnimal()), event.getAnimal().getEyePosition(), 26,
                Emotions.BIAS_SORROW, 1200L, 1200L, 24.0D);
    }

    private static String petPool(Entity pet) {
        if (pet instanceof Wolf) return "jealPetWolf";
        if (pet instanceof Cat || pet instanceof Ocelot) return "jealPetCat";
        return "jealAnimal";
    }
}
