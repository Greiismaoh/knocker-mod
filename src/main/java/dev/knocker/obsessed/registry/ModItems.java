package dev.knocker.obsessed.registry;

import dev.knocker.obsessed.ObsessedKnockerMod;
import dev.knocker.obsessed.item.WhisperItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Rarity;
import net.minecraftforge.common.ForgeSpawnEggItem;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

public final class ModItems {
    public static final DeferredRegister<Item> ITEMS =
            DeferredRegister.create(ForgeRegistries.ITEMS, ObsessedKnockerMod.MODID);

    public static final RegistryObject<Item> WHISPER = ITEMS.register("whisper",
            () -> new WhisperItem(new Item.Properties().stacksTo(1).rarity(Rarity.UNCOMMON)));

    public static final RegistryObject<Item> KNOCKER_SPAWN_EGG = ITEMS.register("knocker_spawn_egg",
            () -> new ForgeSpawnEggItem(ModEntities.KNOCKER, 0x000000, 0xFFFFFF, new Item.Properties()));

    private ModItems() {}
}
