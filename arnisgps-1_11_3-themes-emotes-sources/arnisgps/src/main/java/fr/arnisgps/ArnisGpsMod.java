package fr.arnisgps;

import fr.arnisgps.client.ArnisGpsClient;
import fr.arnisgps.client.GpsConfig;
import fr.arnisgps.pad.GamepadConfig;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.ConfigScreenHandler;
import net.minecraftforge.fml.ModLoadingContext;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.config.ModConfig;
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;
import net.minecraftforge.fml.loading.FMLEnvironment;

@Mod(ArnisGpsMod.MODID)
public class ArnisGpsMod {
    public static final String MODID = "arnisgps";

    public ArnisGpsMod() {
        // Mod 100 % client : ne rien faire sur un serveur dédié.
        if (FMLEnvironment.dist != Dist.CLIENT) return;
        ModLoadingContext.get().registerConfig(ModConfig.Type.CLIENT, GpsConfig.SPEC);
        ModLoadingContext.get().registerConfig(ModConfig.Type.CLIENT, GamepadConfig.SPEC, "arnisgps-gamepad.toml");
        // Mods > ArnisGPS > Configurer : écran de thèmes et de réglages
        ModLoadingContext.get().registerExtensionPoint(ConfigScreenHandler.ConfigScreenFactory.class,
                () -> new ConfigScreenHandler.ConfigScreenFactory((mc, parent) -> new fr.arnisgps.client.ConfigScreen(parent)));
        ArnisGpsClient.init(FMLJavaModLoadingContext.get().getModEventBus());
    }
}
