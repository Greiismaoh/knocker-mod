package dev.knocker.obsessed.logic;

import dev.knocker.obsessed.Config;
import dev.knocker.obsessed.ObsessedKnockerMod;
import dev.knocker.obsessed.entity.KnockerEntity;
import dev.knocker.obsessed.registry.ModItems;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.ItemTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraftforge.event.entity.item.ItemTossEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import javax.annotation.Nullable;

/**
 * "Recuerdos": cosas que sueltas (flores, comida, discos, libros, luces, tesoros...) y que el Knocker recoge, de a
 * una unidad, para guardarlas. Quedan en los datos del jugador (sobreviven a la muerte y al relog).
 *
 * Despues las menciona (pools memTake*, memTalk*), y con buen vinculo a veces te devuelve una como "regalo"
 * (memGive*) o decide quedarsela como cosa suya (memKeep*, y entonces ya no la devuelve).
 *
 * Caminos para recoger: lo que TIRAS al suelo (ItemTossEvent) y lo que queda tirado cerca cuando tu inventario
 * esta lleno. Nunca coge armas, herramientas, armadura, bloques a granel ni La Susurro. Tiene un cooldown largo.
 */
@Mod.EventBusSubscriber(modid = ObsessedKnockerMod.MODID)
public final class Memories {
    public static final String[] KINDS = {"flower", "food", "disc", "treasure", "book", "light", "thing"};
    private static final int MAX = 10;
    private static final long COOLDOWN = 1800L; // 90 s entre dos recogidas
    private static final double[] CHANCE = {0.12D, 0.30D, 0.50D, 0.70D};
    private static final String KEY = "memories";

    private Memories() {}

    // --- que le interesa ----------------------------------------------------------------------------

    private static boolean has(String id, String... parts) {
        for (String s : parts) if (id.contains(s)) return true;
        return false;
    }

    /** Tipo de recuerdo del objeto, o null si no le interesa. */
    @Nullable
    public static String classify(ItemStack s) {
        if (s.isEmpty() || s.hasTag()) return null; // solo objetos "limpios": sin nombre, encantamientos, etc.
        Item i = s.getItem();
        if (i == ModItems.WHISPER.get()) return null;
        if (s.is(ItemTags.MUSIC_DISCS)) return "disc";
        if (s.is(ItemTags.FLOWERS)) return "flower";
        if (i == Items.DIAMOND || i == Items.EMERALD || i == Items.GOLD_INGOT || i == Items.NETHERITE_INGOT
                || i == Items.AMETHYST_SHARD || i == Items.LAPIS_LAZULI || i == Items.NETHER_STAR) return "treasure";
        if (i.isEdible()) {
            return (i == Items.ROTTEN_FLESH || i == Items.SPIDER_EYE || i == Items.POISONOUS_POTATO) ? null : "food";
        }
        String id = BuiltInRegistries.ITEM.getKey(i).getPath();
        if (has(id, "book", "paper", "map")) return "book";
        if (has(id, "torch", "lantern", "candle")) return "light";
        if (has(id, "stick", "rotten", "bone", "gunpowder", "string", "arrow", "slime", "flint", "feather")) return null;
        if (i instanceof BlockItem || i.canBeDepleted()) return null;
        return "thing";
    }

    private static double weight(String kind) {
        return switch (kind) {
            case "disc", "flower" -> 1.0D;
            case "book", "light" -> 0.8D;
            case "food" -> 0.7D;
            case "treasure" -> 0.6D;
            default -> 0.25D;
        };
    }

    public static String cap(String kind) {
        return Character.toUpperCase(kind.charAt(0)) + kind.substring(1);
    }

    // --- almacen ------------------------------------------------------------------------------------

    private static ListTag list(ServerPlayer p) {
        CompoundTag d = BondManager.data(p);
        if (!d.contains(KEY, Tag.TAG_LIST)) d.put(KEY, new ListTag());
        return d.getList(KEY, Tag.TAG_COMPOUND);
    }

    public static int count(ServerPlayer p) {
        return list(p).size();
    }

    private static void store(ServerPlayer p, ItemStack one, String kind) {
        ListTag l = list(p);
        if (l.size() >= MAX) {
            // makes room by forgetting the oldest one that it did not decide to keep for itself
            for (int i = 0; i < l.size(); i++) {
                if (!l.getCompound(i).getBoolean("Kept")) {
                    l.remove(i);
                    break;
                }
            }
            if (l.size() >= MAX) return;
        }
        CompoundTag e = new CompoundTag();
        e.putString("Id", BuiltInRegistries.ITEM.getKey(one.getItem()).toString());
        e.putString("Kind", kind);
        e.putBoolean("Kept", false);
        e.putLong("At", p.level().getGameTime());
        l.add(e);
    }

    private static ItemStack stackOf(CompoundTag e) {
        Item item = BuiltInRegistries.ITEM.get(new ResourceLocation(e.getString("Id")));
        return item == Items.AIR ? ItemStack.EMPTY : new ItemStack(item);
    }

    /** One keepsake to leave next to the bed (it goes back to you; empty if it has none to give). */
    public static ItemStack takeForGift(ServerPlayer p, RandomSource rnd) {
        ListTag l = list(p);
        for (int tries = 0; tries < 4 && !l.isEmpty(); tries++) {
            int idx = rnd.nextInt(l.size());
            CompoundTag e = l.getCompound(idx);
            if (e.getBoolean("Kept")) continue;
            ItemStack s = stackOf(e);
            l.remove(idx);
            if (!s.isEmpty()) return s;
        }
        return ItemStack.EMPTY;
    }

    // --- recoger ------------------------------------------------------------------------------------

    @SubscribeEvent
    public static void onToss(ItemTossEvent event) {
        if (!Config.MEMORIES.get() || !(event.getPlayer() instanceof ServerPlayer p)) return;
        ItemEntity drop = event.getEntity();
        String kind = classify(drop.getItem());
        if (kind == null) return;
        KnockerEntity k = KnockerEntity.findAny(p.server);
        if (k == null || !k.isAlive() || k.level() != p.level() || k.isDayHidden() || k.distanceTo(p) > 24.0D) return;
        long now = p.level().getGameTime();
        if (now - BondManager.getLong(p, "mem_cd", -1_000_000L) < COOLDOWN) return;
        int tier = BondManager.getTier(p);
        RandomSource rnd = p.getRandom();
        if (rnd.nextDouble() >= CHANCE[tier] * weight(kind)) return;
        // it waits to see whether you pick it back up
        Scheduler.later(90 + rnd.nextInt(80), () -> consider(k, p, drop, kind));
    }

    private static void consider(KnockerEntity k, ServerPlayer p, ItemEntity drop, String kind) {
        if (drop.isRemoved() || !drop.isAlive() || k.isRemoved() || !k.isAlive() || p.hasDisconnected()) return;
        if (!k.isIdle() || k.isDayHidden() || k.level() != drop.level() || k.distanceTo(drop) > 28.0D) return;
        if (p.distanceTo(drop) < 3.0D && p.getInventory().getFreeSlot() >= 0) return; // you are about to take it back
        k.startCollect(drop, p, kind);
    }

    /** Called by the Knocker when it reaches the item. */
    public static void take(KnockerEntity k, ServerPlayer p, ItemEntity item, String kind) {
        ItemStack stack = item.getItem();
        if (item.isRemoved() || stack.isEmpty()) return;
        ItemStack one = stack.copy();
        one.setCount(1);
        ItemStack rest = stack.copy();
        rest.shrink(1);
        if (rest.isEmpty()) item.discard();
        else item.setItem(rest);
        store(p, one, kind);
        k.level().playSound(null, k.blockPosition(), SoundEvents.ITEM_PICKUP, SoundSource.NEUTRAL, 0.5F, 0.8F);
        Reactions.fire(k, p, "memTake" + cap(kind), 0L, 0, KnockerEntity.ANIM_TILT, 40.0D, false);
    }

    // --- cada segundo, mientras esta cerca -----------------------------------------------------------

    public static void tick(KnockerEntity k, ServerLevel sl, ServerPlayer p) {
        if (!Config.MEMORIES.get() || k.isDayHidden() || !k.isIdle()) return;
        int tier = BondManager.getTier(p);
        RandomSource rnd = p.getRandom();
        long now = sl.getGameTime();

        // things left lying around because your inventory is full
        if (tier >= 1 && p.getInventory().getFreeSlot() < 0 && rnd.nextInt(8) == 0
                && now - BondManager.getLong(p, "mem_cd", -1_000_000L) >= COOLDOWN) {
            for (ItemEntity ie : sl.getEntitiesOfClass(ItemEntity.class, p.getBoundingBox().inflate(6.0D), e -> e.tickCount > 120)) {
                String kind = classify(ie.getItem());
                if (kind == null || kind.equals("thing")) continue;
                if (rnd.nextDouble() < CHANCE[tier] * weight(kind) * 1.5D) {
                    k.startCollect(ie, p, kind);
                    return;
                }
            }
        }

        // sometimes it brings one up, gives it back or decides to keep it
        if (tier >= 1 && count(p) > 0 && rnd.nextInt(240) == 0) recall(k, p, tier, rnd);
    }

    private static void recall(KnockerEntity k, ServerPlayer p, int tier, RandomSource rnd) {
        ListTag l = list(p);
        if (l.isEmpty()) return;
        int idx = rnd.nextInt(l.size());
        CompoundTag e = l.getCompound(idx);
        String kind = e.getString("Kind");
        boolean kept = e.getBoolean("Kept");
        if (!Dialogue.has("memTalk" + cap(kind))) return;

        if (kept) {
            Reactions.fire(k, p, "memKept", 6000L, 2, KnockerEntity.ANIM_NONE, 24.0D, false);
            return;
        }
        if (tier >= 2 && rnd.nextFloat() < (tier == 2 ? 0.35F : 0.20F)) {
            ItemStack back = stackOf(e);
            if (!back.isEmpty() && Reactions.fire(k, p, "memGive" + cap(kind), 600L, 2, KnockerEntity.ANIM_GIFT, 24.0D, false)) {
                l.remove(idx);
                if (!p.getInventory().add(back)) p.drop(back, false);
                k.hearts(3);
            }
            return;
        }
        if (tier == 3 && rnd.nextFloat() < 0.40F) {
            if (Reactions.fire(k, p, "memKeep" + cap(kind), 600L, 3, KnockerEntity.ANIM_SHY, 24.0D, false)) {
                e.putBoolean("Kept", true);
            }
            return;
        }
        Reactions.fire(k, p, "memTalk" + cap(kind), 3600L, 1, KnockerEntity.ANIM_TILT, 24.0D, false);
    }
}
