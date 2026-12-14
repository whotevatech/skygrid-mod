package com.skygrid.world;

import com.skygrid.SkyGridMod;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ChunkMap;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.levelgen.NoiseGeneratorSettings;
import net.minecraft.world.level.levelgen.RandomState;

import java.lang.reflect.Field;
import java.lang.reflect.Modifier;

/**
 * Gives SkyGrid levels a real climate sampler so biomes vary.
 *
 * <h2>Why this exists</h2>
 * ChunkMap builds a level's {@link RandomState} in its constructor. Only a
 * {@code NoiseBasedChunkGenerator} gets its own noise settings; every other
 * generator, SkyGrid included, gets {@code NoiseGeneratorSettings.dummy()},
 * whose noise router is all zeros. A {@code multi_noise} biome source then
 * samples temperature/humidity/continentalness/erosion/depth/weirdness as 0
 * everywhere and returns the same biome for the whole dimension (river in the
 * overworld). Biome-gated bee mutations, Nature's Compass and /locate biome
 * all broke on that.
 *
 * <h2>What it does</h2>
 * On level load, before any chunk is generated, it swaps ChunkMap's
 * RandomState for one built from the vanilla noise settings of the matching
 * dimension. Biome placement, /locate biome and anything else that reads
 * {@code ServerChunkCache.randomState()} then sees vanilla climate noise.
 * Chunks generated earlier keep the biomes already stored in them.
 *
 * <h2>Why reflection, not a mixin</h2>
 * Mixins in :common have no refmap on Fabric (Loom only generates one for the
 * fabric source set), so a common mixin would work in dev and fail in a
 * production Fabric install. The field is found by TYPE, not name, so the
 * same code works under Mojang names (NeoForge, dev) and intermediary names
 * (production Fabric). ChunkMap has exactly one RandomState field on 1.21.1.
 *
 * <h2>Side effect</h2>
 * The grid's own per-block random comes from this RandomState too. Overworld
 * and End settings use the same (non-legacy) random source as the dummy, so
 * those grids are unchanged. Nether settings use the legacy random source, so
 * NEWLY generated Nether chunks roll different blocks than before. Existing
 * chunks are untouched and the grid has no visible seam.
 */
public final class SkyGridClimate {

    private static volatile Field randomStateField;

    private SkyGridClimate() {}

    /** Call from each loader's level-load hook, before anything generates chunks. */
    public static void install(ServerLevel level) {
        if (!(level.getChunkSource().getGenerator() instanceof SkyGridChunkGenerator gen)) return;

        ResourceKey<NoiseGeneratorSettings> settingsKey = settingsFor(gen.dimension());
        try {
            // Same call ChunkMap makes for a NoiseBasedChunkGenerator.
            var registries = level.registryAccess();
            NoiseGeneratorSettings settings = registries.registryOrThrow(Registries.NOISE_SETTINGS).getOrThrow(settingsKey);
            RandomState real = RandomState.create(settings, registries.lookupOrThrow(Registries.NOISE), level.getSeed());
            Field field = randomStateField();
            field.set(level.getChunkSource().chunkMap, real);
            SkyGridMod.LOGGER.info("SkyGrid: {} now samples biomes with {} climate noise",
                level.dimension().location(), settingsKey.location());
        } catch (Exception e) {
            // Never block a world from loading over this — it only costs biome variety.
            SkyGridMod.LOGGER.error("SkyGrid: could not install climate sampler for {}; biomes will be uniform",
                level.dimension().location(), e);
        }
    }

    private static ResourceKey<NoiseGeneratorSettings> settingsFor(String dimension) {
        return switch (dimension) {
            case "nether" -> NoiseGeneratorSettings.NETHER;
            case "end"    -> NoiseGeneratorSettings.END;
            default       -> NoiseGeneratorSettings.OVERWORLD;
        };
    }

    private static Field randomStateField() throws NoSuchFieldException {
        Field cached = randomStateField;
        if (cached != null) return cached;

        Field found = null;
        for (Field f : ChunkMap.class.getDeclaredFields()) {
            if (f.getType() == RandomState.class && !Modifier.isStatic(f.getModifiers())) {
                if (found != null) {
                    throw new NoSuchFieldException("ChunkMap has more than one RandomState field");
                }
                found = f;
            }
        }
        if (found == null) throw new NoSuchFieldException("ChunkMap has no RandomState field");

        found.setAccessible(true);
        randomStateField = found;
        return found;
    }
}
