package com.akitain.minecartsoverhaul.train;

import com.akitain.minecartsoverhaul.registry.block.Track;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.entity.vehicle.minecart.AbstractMinecart;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BaseRailBlock;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.PoweredRailBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

/** An unpowered powered rail is a station: locomotives see it coming and stop on its centre, whatever their speed. */
public final class StationStop {
    private static final int SIGHT_BLOCKS = 24;
    /** Stops a train running at 40 blocks per second in 20 blocks. */
    private static final double BRAKING = 0.1;

    private StationStop() {}

    /** Highest speed, in blocks per tick, that still lets the locomotive stop at the station ahead of it. */
    public static double speedLimit(Level level, AbstractMinecart locomotive, Vec3 forward) {
        double distance = distanceToStation(level, locomotive, forward);
        return Math.min(distance, Math.sqrt(2.0 * BRAKING * distance));
    }

    private static double distanceToStation(Level level, AbstractMinecart locomotive, Vec3 forward) {
        BlockPos pos = locomotive.getCurrentBlockPosOrRailBelow();
        BlockState rail = level.getBlockState(pos);
        if (!BaseRailBlock.isRail(rail)) return Double.POSITIVE_INFINITY;

        Direction heading = Direction.getApproximateNearest(forward.x, 0.0, forward.z);
        double distance = pos.getBottomCenter().subtract(locomotive.position()).dot(heading.getUnitVec3());
        for (int i = 0; i < SIGHT_BLOCKS; i++) {
            if (isStation(rail)) return Math.max(0.0, distance);
            heading = Track.exit(rail, heading);
            pos = heading == null ? null : Track.next(level, pos, heading);
            if (pos == null) return Double.POSITIVE_INFINITY;
            rail = level.getBlockState(pos);
            distance++;
        }
        return Double.POSITIVE_INFINITY;
    }

    private static boolean isStation(BlockState rail) {
        return rail.is(Blocks.POWERED_RAIL) && !rail.getValue(PoweredRailBlock.POWERED);
    }
}
