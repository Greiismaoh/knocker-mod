package dev.knocker.obsessed;

import dev.knocker.obsessed.network.ModNetwork;
import dev.knocker.obsessed.registry.ModEntities;
import dev.knocker.obsessed.registry.ModItems;
import dev.knocker.obsessed.registry.ModSounds;
import dev.knocker.obsessed.registry.ModTabs;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.fml.ModLoadingContext;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.config.ModConfig;
import net.minecraftforge.fml.event.lifecycle.FMLCommonSetupEvent;
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;

/**
 * The Obsessed Knocker - Forge 1.20.1 port of the Bedrock add-on by Poosh.
 * Original concept by m_productions15 (Java).
 */
@Mod(ObsessedKnockerMod.MODID)
public class ObsessedKnockerMod {
    public static final String MODID = "obsessedknocker";

    public ObsessedKnockerMod() {
        IEventBus bus = FMLJavaModLoadingContext.get().getModEventBus();
        ModEntities.ENTITIES.register(bus);
        ModItems.ITEMS.register(bus);
        ModSounds.SOUNDS.register(bus);
        ModTabs.TABS.register(bus);
        bus.addListener(this::commonSetup);
        ModLoadingContext.get().registerConfig(ModConfig.Type.COMMON, Config.SPEC);
    }

    private void commonSetup(final FMLCommonSetupEvent event) {
        event.enqueueWork(ModNetwork::register);
    }
}
