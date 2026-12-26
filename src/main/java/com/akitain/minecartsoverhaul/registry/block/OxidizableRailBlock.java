package com.akitain.minecartsoverhaul.registry.block;

import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.InsideBlockEffectApplier;
import net.minecraft.world.entity.vehicle.minecart.AbstractMinecart;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.LevelEvent;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.WeatheringCopper;
import net.minecraft.world.level.block.state.BlockState;

public class OxidizableRailBlock extends CopperRailBlock implements WeatheringCopper {

    // Each random tick rolls vanilla degradation up to this many times for an effective ~Nx
    // weathering rate over a vanilla copper block in the same location.
    private static final int DEGRADATION_ROLLS_PER_TICK = 4;
    // Wheels polish the copper: each cart that rolls over has about this chance to undo one stage of weathering.
    private static final float POLISH_CHANCE = 1.0F / 16.0F;

    public static final MapCodec<OxidizableRailBlock> CODEC = RecordCodecBuilder.mapCodec(
            instance -> instance.group(
                    WeatheringCopper.WeatherState.CODEC.fieldOf("weathering_state").forGetter(OxidizableRailBlock::getDegradationLevel),
                    propertiesCodec()
            ).apply(instance, OxidizableRailBlock::new)
    );

    public OxidizableRailBlock(WeatherState oxidationLevel, Properties settings) {
        super(oxidationLevel, settings);
    }

    @Override
    public MapCodec<OxidizableRailBlock> codec() {
        return CODEC;
    }

    @Override
    public WeatherState getAge() {
        return getDegradationLevel();
    }

    @Override
    protected void entityInside(BlockState state, Level level, BlockPos pos, Entity entity, InsideBlockEffectApplier effects, boolean intersects) {
        super.entityInside(state, level, pos, entity, effects, intersects);
        if (!(level instanceof ServerLevel server) || !(entity instanceof AbstractMinecart)) return;

        // Slow carts stay on the rail for several ticks, so weigh each tick by the share of the rail it covers.
        double covered = Math.min(1.0, entity.getDeltaMovement().horizontalDistance());
        if (level.getRandom().nextFloat() < POLISH_CHANCE * covered) polish(state, server, pos);
    }

    private static void polish(BlockState state, ServerLevel level, BlockPos pos) {
        WeatheringCopper.getPrevious(state).ifPresent(polished -> {
            level.setBlockAndUpdate(pos, polished);
            level.levelEvent(LevelEvent.PARTICLES_SCRAPE, pos, 0);
        });
    }

    @Override
    public boolean isRandomlyTicking(BlockState state) {
        return WeatheringCopper.getNext(state.getBlock()).isPresent();
    }

    @Override
    protected void randomTick(BlockState state, ServerLevel world, BlockPos pos, RandomSource random) {
        for (int i = 0; i < DEGRADATION_ROLLS_PER_TICK; i++) {
            this.changeOverTime(state, world, pos, random);
            // Stop early once the stage advanced; otherwise multiple rolls could skip a tier.
            if (world.getBlockState(pos) != state) return;
        }
    }
}
