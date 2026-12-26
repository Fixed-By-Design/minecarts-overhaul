package com.akitain.minecartsoverhaul.registry.block;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.BaseRailBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.RailShape;
import org.jspecify.annotations.Nullable;

/** Walks from one rail to the next, the way a cart would. */
public final class Track {
    private static final int[] SLOPE_OFFSETS = {0, 1, -1};

    private Track() {}

    /** The rail reached by leaving {@code pos} in this direction, on the same level or one block up or down. */
    @Nullable
    public static BlockPos next(BlockGetter level, BlockPos pos, Direction heading) {
        for (int offset : SLOPE_OFFSETS) {
            BlockPos candidate = pos.relative(heading).above(offset);
            if (BaseRailBlock.isRail(level.getBlockState(candidate))) return candidate;
        }
        return null;
    }

    /** Where a cart travelling this way leaves the rail, or null when the rail does not lead anywhere from there. */
    @Nullable
    public static Direction exit(BlockState rail, Direction heading) {
        Direction[] ends = ends(rail.getValue(((BaseRailBlock) rail.getBlock()).getShapeProperty()));
        if (ends[0] == heading.getOpposite()) return ends[1];
        if (ends[1] == heading.getOpposite()) return ends[0];
        return ends[0] == heading || ends[1] == heading ? heading : null;
    }

    public static Direction[] ends(RailShape shape) {
        return switch (shape) {
            case NORTH_SOUTH, ASCENDING_NORTH, ASCENDING_SOUTH -> new Direction[]{Direction.NORTH, Direction.SOUTH};
            case EAST_WEST, ASCENDING_EAST, ASCENDING_WEST -> new Direction[]{Direction.EAST, Direction.WEST};
            case SOUTH_EAST -> new Direction[]{Direction.SOUTH, Direction.EAST};
            case SOUTH_WEST -> new Direction[]{Direction.SOUTH, Direction.WEST};
            case NORTH_WEST -> new Direction[]{Direction.NORTH, Direction.WEST};
            case NORTH_EAST -> new Direction[]{Direction.NORTH, Direction.EAST};
        };
    }

    /** The uphill direction of a sloped rail, or null on flat track. */
    @Nullable
    public static Direction uphill(RailShape shape) {
        return switch (shape) {
            case ASCENDING_EAST -> Direction.EAST;
            case ASCENDING_WEST -> Direction.WEST;
            case ASCENDING_NORTH -> Direction.NORTH;
            case ASCENDING_SOUTH -> Direction.SOUTH;
            default -> null;
        };
    }
}
