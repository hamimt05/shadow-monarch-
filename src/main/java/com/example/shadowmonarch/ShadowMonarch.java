package com.example.shadowmonarch;

import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.BuildCreativeModeTabContentsEvent;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

@Mod(ShadowMonarch.MODID)
public class ShadowMonarch {
    public static final String MODID = "shadowmonarch";

    public static final DeferredRegister<Item> ITEMS = DeferredRegister.create(ForgeRegistries.ITEMS, MODID);
    public static final RegistryObject<Item> CORE = ITEMS.register("shadow_core",
            () -> new ShadowCoreItem(new Item.Properties().stacksTo(1).fireResistant()));
    public static final RegistryObject<Item> FANG = ITEMS.register("shadow_fang",
            () -> new ShadowFangItem(new Item.Properties().stacksTo(1).fireResistant()));

    public ShadowMonarch() {
        IEventBus modBus = FMLJavaModLoadingContext.get().getModEventBus();
        ITEMS.register(modBus);
        modBus.addListener(this::addToTabs);
        MinecraftForge.EVENT_BUS.register(new ShadowEvents());
    }

    private void addToTabs(BuildCreativeModeTabContentsEvent event) {
        if (event.getTabKey() == CreativeModeTabs.COMBAT) {
            event.accept(CORE.get());
            event.accept(FANG.get());
        }
    }
}
