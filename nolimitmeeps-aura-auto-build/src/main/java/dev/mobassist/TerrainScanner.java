package dev.mobassist;

import net.minecraft.core.BlockPos;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;

/**
 * Real block/fluid sampling for terrain risk. Nothing here looks at textures, colours or names:
 * every decision reads {@link BlockState}, {@link FluidState} and block tags from the world.
 */
public final class TerrainScanner {

    /** How far ahead the movement code looks, in blocks. */
    public static final double LOOKAHEAD = 2.8D;
    /** Height difference that counts as a dangerous drop. */
    public static final int MAX_SAFE_DROP = 3;
    /** Blocks scanned downwards when looking for ground. */
    public static final int GROUND_SCAN = 6;

    public enum Risk {
        /** Walkable and dry. */
        SAFE,
        /** Flowing or still water, waterlogged block, bubble column. */
        WATER,
        /** Lava, magma, fire, campfire, lava-logged. */
        LAVA,
        /** No ground within {@link #MAX_SAFE_DROP}, or an open void gap. */
        CLIFF,
        /** Cactus, sweet berries, powder snow, wither rose and similar contact damage. */
        HAZARD,
        /** Solid wall at body height. */
        BLOCKED
    }

    private TerrainScanner() {
    }

    /** Risk of the block column at {@code pos} when approached from {@code from}. */
    public static Risk probe(Level level, BlockPos pos, Vec3 from) {
        if (level == null || pos == null) {
            return Risk.SAFE;
        }
        // Body space (two blocks tall) at the probe position.
        for (int dy = 0; dy <= 1; dy++) {
            BlockPos check = pos.above(dy);
            Risk risk = riskOfBlock(level, check);
            if (risk != Risk.SAFE) {
                return risk;
            }
        }

        BlockPos ground = pos.below();
        Risk groundRisk = riskOfBlock(level, ground);
        if (groundRisk == Risk.LAVA || groundRisk == Risk.WATER) {
            return groundRisk;
        }
        if (groundRisk == Risk.HAZARD) {
            return Risk.HAZARD;
        }

        if (!hasSupport(level, pos)) {
            int drop = dropDepth(level, pos);
            if (drop >= MAX_SAFE_DROP || drop < 0) {
                return Risk.CLIFF;
            }
        }

        if (from != null && from.y - pos.getY() > 1.05D) {
            // Stepping up more than one block: too steep to walk naturally.
            return Risk.BLOCKED;
        }
        return Risk.SAFE;
    }

    private static Risk riskOfBlock(Level level, BlockPos pos) {
        FluidState fluid = level.getFluidState(pos);
        if (!fluid.isEmpty()) {
            if (fluid.is(FluidTags.LAVA)) {
                return Risk.LAVA;
            }
            if (fluid.is(FluidTags.WATER)) {
                return Risk.WATER;
            }
        }
        BlockState state = level.getBlockState(pos);
        if (state.isAir()) {
            return Risk.SAFE;
        }
        if (state.is(Blocks.LAVA) || state.is(Blocks.MAGMA_BLOCK) || state.is(Blocks.FIRE)
                || state.is(Blocks.SOUL_FIRE) || state.is(Blocks.CAMPFIRE) || state.is(Blocks.SOUL_CAMPFIRE)) {
            return Risk.LAVA;
        }
        if (state.is(Blocks.WATER) || state.is(Blocks.BUBBLE_COLUMN) || state.is(Blocks.KELP)
                || state.is(Blocks.KELP_PLANT) || state.is(Blocks.SEAGRASS) || state.is(Blocks.TALL_SEAGRASS)) {
            return Risk.WATER;
        }
        if (state.is(Blocks.CACTUS) || state.is(Blocks.SWEET_BERRY_BUSH) || state.is(Blocks.POWDER_SNOW)
                || state.is(Blocks.WITHER_ROSE) || state.is(Blocks.MAGMA_BLOCK) || state.is(Blocks.COBWEB)) {
            return Risk.HAZARD;
        }
        if (state.is(Blocks.LADDER) || state.is(Blocks.VINE) || state.is(Blocks.SCAFFOLDING)
                || state.is(Blocks.TWISTING_VINES) || state.is(Blocks.WEEPING_VINES)) {
            return Risk.SAFE;
        }
        // Solid collision at body height blocks the path.
        if (!state.getCollisionShape(level, pos, CollisionContext.empty()).isEmpty()) {
            return Risk.BLOCKED;
        }
        return Risk.SAFE;
    }

    /** True when there is walkable ground directly under the block position. */
    public static boolean hasSupport(Level level, BlockPos pos) {
        BlockPos below = pos.below();
        BlockState state = level.getBlockState(below);
        if (state.isAir()) {
            return false;
        }
        if (!state.getFluidState().isEmpty()) {
            return false;
        }
        return !state.getCollisionShape(level, below, CollisionContext.empty()).isEmpty();
    }

    /** Distance to the first solid ground below {@code pos}; {@code -1} when there is none. */
    public static int dropDepth(Level level, BlockPos pos) {
        for (int dy = 1; dy <= GROUND_SCAN + MAX_SAFE_DROP; dy++) {
            BlockPos below = pos.below(dy);
            if (below.getY() < level.getMinY()) {
                return -1;
            }
            BlockState state = level.getBlockState(below);
            if (!state.getFluidState().isEmpty()) {
                // Water or lava underneath is not usable ground for walking purposes.
                return -1;
            }
            if (!state.isAir() && !state.getCollisionShape(level, below, CollisionContext.empty()).isEmpty()) {
                return dy - 1;
            }
        }
        return -1;
    }

    /** Scans the path towards {@code headingDegrees} and returns the worst risk found. */
    public static Risk scanHeading(Level level, Vec3 origin, float headingDegrees) {
        double radians = Math.toRadians(headingDegrees);
        double dx = -Math.sin(radians);
        double dz = Math.cos(radians);
        Risk worst = Risk.SAFE;
        for (double step = 0.9D; step <= LOOKAHEAD; step += 0.9D) {
            int x = (int) Math.floor(origin.x + dx * step);
            int z = (int) Math.floor(origin.z + dz * step);
            BlockPos pos = BlockPos.containing(x + 0.5D, origin.y, z + 0.5D);
            Risk risk = probe(level, pos, origin);
            worst = worse(worst, risk);
            if (worst == Risk.LAVA || worst == Risk.CLIFF) {
                return worst;
            }
        }
        return worst;
    }

    /** Ordering used to pick the safest of several candidate headings. */
    public static Risk worse(Risk a, Risk b) {
        return severity(b) > severity(a) ? b : a;
    }

    public static int severity(Risk risk) {
        return switch (risk) {
            case SAFE -> 0;
            case BLOCKED -> 1;
            case HAZARD -> 2;
            case WATER -> 3;
            case CLIFF -> 4;
            case LAVA -> 5;
        };
    }

    /**
     * Looks for the nearest dry, supported position around the player - used when MobAssist is
     * swimming and wants to get back onto land.
     */
    public static Vec3 nearestLand(Level level, Vec3 origin, int radius) {
        Vec3 best = null;
        double bestDistance = Double.MAX_VALUE;
        BlockPos base = BlockPos.containing(origin.x, origin.y, origin.z);
        for (int dx = -radius; dx <= radius; dx++) {
            for (int dz = -radius; dz <= radius; dz++) {
                for (int dy = -2; dy <= 2; dy++) {
                    BlockPos candidate = base.offset(dx, dy, dz);
                    if (probe(level, candidate, null) != Risk.SAFE) {
                        continue;
                    }
                    if (!hasSupport(level, candidate)) {
                        continue;
                    }
                    double distance = candidate.distSqr(base);
                    if (distance < bestDistance && distance > 0.5D) {
                        bestDistance = distance;
                        best = Vec3.atBottomCenterOf(candidate);
                    }
                }
            }
        }
        return best;
    }

    /** True when the player's own block space contains water (swimming or standing in a stream). */
    public static boolean isInWater(Level level, Vec3 position) {
        BlockPos pos = BlockPos.containing(position.x, position.y, position.z);
        FluidState feet = level.getFluidState(pos);
        FluidState legs = level.getFluidState(pos.below());
        return feet.is(FluidTags.WATER) || legs.is(FluidTags.WATER);
    }

    /** True when the player's own block space is unsafe to stand in. */
    public static Risk standingRisk(Level level, Vec3 position) {
        BlockPos pos = BlockPos.containing(position.x, position.y, position.z);
        Risk feet = riskOfBlock(level, pos);
        if (feet == Risk.LAVA || feet == Risk.WATER || feet == Risk.HAZARD) {
            return feet;
        }
        return riskOfBlock(level, pos.below());
    }
}
