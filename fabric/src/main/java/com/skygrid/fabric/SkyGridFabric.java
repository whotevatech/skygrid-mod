package com.skygrid.fabric;

import com.skygrid.SkyGridCommands;
import com.skygrid.SkyGridMod;
import com.skygrid.world.SkyGridClimate;
import com.skygrid.SkyGridPlatform;
import com.skygrid.world.SkyGridChunkGenerator;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerWorldEvents;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.Level;

public class SkyGridFabric implements ModInitializer {

    @Override
    public void onInitialize() {
        SkyGridMod.init();

        Registry.register(
            BuiltInRegistries.CHUNK_GENERATOR,
            ResourceLocation.fromNamespaceAndPath(SkyGridMod.MOD_ID, "skygrid"),
            SkyGridChunkGenerator.CODEC
        );
        SkyGridMod.LOGGER.info("SkyGrid chunk generator registered (Fabric).");

        ServerWorldEvents.LOAD.register((server, level) -> {
            // Must run before placeIfNeeded, which generates the spawn chunks.
            SkyGridClimate.install(level);
            if (level.dimension() == Level.OVERWORLD) {
                SkyGridPlatform.placeIfNeeded(level);
            }
        });

        ServerLifecycleEvents.SERVER_STARTED.register(SkyGridMod::onServerStarted);

        CommandRegistrationCallback.EVENT.register(
            (dispatcher, registryAccess, environment) -> SkyGridCommands.register(dispatcher));
    }
}
