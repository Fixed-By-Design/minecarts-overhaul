package com.akitain.minecartsoverhaul.registry.block;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.PoweredRailBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.RailShape;
import net.minecraft.world.level.gamerules.GameRules;

public final class RailSpeed {
    /** Longest run of powered or activator rails still treated as part of the copper line around it. */
    private static final int MAX_RUN = 16;

    private RailSpeed() {}

    /** Maximum speed on a rail, in blocks per second. */
    public static double maxBlocksPerSecond(ServerLevel level, BlockPos pos, BlockState rail) {
        if (rail.getBlock() instanceof CopperRailBlock) return CopperRailBlock.getMaxVelocity(rail);
        double vanilla = level.getGameRules().get(GameRules.MAX_MINECART_SPEED);
        if (!(rail.getBlock() instanceof PoweredRailBlock)) return vanilla;
        return Math.max(vanilla, surroundingCopperSpeed(level, pos, rail.getValue(PoweredRailBlock.SHAPE)));
    }

    // There is no copper version of powered and activator rails, so they take the speed of the line they sit in.
    private static double surroundingCopperSpeed(ServerLevel level, BlockPos pos, RailShape shape) {
        Direction[] ends = Track.ends(shape);
        return Math.max(copperSpeedTowards(level, pos, ends[0]), copperSpeedTowards(level, pos, ends[1]));
    }

    private static double copperSpeedTowards(ServerLevel level, BlockPos start, Direction direction) {
        BlockPos pos = start;
        for (int i = 0; i < MAX_RUN; i++) {
            pos = Track.next(level, pos, direction);
            if (pos == null) return 0.0;
            BlockState rail = level.getBlockState(pos);
            if (rail.getBlock() instanceof CopperRailBlock) return CopperRailBlock.getMaxVelocity(rail);
            if (!(rail.getBlock() instanceof PoweredRailBlock)) return 0.0;
        }
        return 0.0;
    }
}
