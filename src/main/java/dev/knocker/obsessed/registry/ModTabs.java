package dev.knocker.obsessed.registry;

import dev.knocker.obsessed.ObsessedKnockerMod;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.RegistryObject;

public final class ModTabs {
    public static final DeferredRegister<CreativeModeTab> TABS =
            DeferredRegister.create(Registries.CREATIVE_MODE_TAB, ObsessedKnockerMod.MODID);

    public static final RegistryObject<CreativeModeTab> MAIN = TABS.register("main",
            () -> CreativeModeTab.builder()
                    .title(Component.translatable("itemGroup.obsessedknocker"))
                    .icon(() -> new ItemStack(ModItems.WHISPER.get()))
                    .displayItems((params, output) -> {
                        output.accept(ModItems.WHISPER.get());
                        output.accept(ModItems.KNOCKER_SPAWN_EGG.get());
                    })
                    .build());

    private ModTabs() {}
}
