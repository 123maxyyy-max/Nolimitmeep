package dev.mobassist;

import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

/**
 * Survival gate. Everything that moves the player asks this class first; it answers one of four
 * states and takes priority over target tracking.
 */
public final class SafetySystem {

    public enum Decision {
        /** Pursuing the target is allowed. */
        PROCEED,
        /** A hazard is ahead: stop moving, keep looking. */
        HOLD,
        /** Health is critical or the player is standing in danger: back away. */
        RETREAT,
        /** Automated movement must not run at all (dead, creative-flying, multiplayer, ...). */
        STOP
    }

    public enum Reason {
        OK("Clear"),
        LOW_HEALTH("Low health"),
        HAZARD_AHEAD("Hazard ahead"),
        WATER_AHEAD("Water ahead"),
        CLIFF_AHEAD("Cliff ahead"),
        LAVA_AHEAD("Lava ahead"),
        IN_WATER("In water"),
        NO_ROUTE("No safe route"),
        DEAD("Not alive"),
        NO_TARGET("No target"),
        DISABLED("Disabled"),
        NOT_SINGLEPLAYER("Multiplayer blocked");

        private final String label;

        Reason(String label) {
            this.label = label;
        }

        public String label() {
            return label;
        }
    }

    /** Result of a safety evaluation. */
    public record Status(Decision decision, Reason reason, float heading) {
    }

    private static final Status PROCEED = new Status(Decision.PROCEED, Reason.OK, Float.NaN);

    private final MobAssistConfig config;

    public SafetySystem(MobAssistConfig config) {
        this.config = config;
    }

    public Status evaluate(Minecraft minecraft, LivingEntity target, float desiredHeading) {
        if (minecraft.player == null || minecraft.level == null) {
            return new Status(Decision.STOP, Reason.DEAD, Float.NaN);
        }
        LocalPlayer player = minecraft.player;
        if (!player.isAlive() || player.isDeadOrDying() || player.isRemoved()) {
            return new Status(Decision.STOP, Reason.DEAD, Float.NaN);
        }
        if (player.isSpectator() || player.getAbilities().flying || player.isSleeping()) {
            return new Status(Decision.STOP, Reason.DEAD, Float.NaN);
        }
        if (!minecraft.hasSingleplayerServer() && !config.allowMultiplayer) {
            // Automated movement is opt-in on multiplayer connections.
            return new Status(Decision.STOP, Reason.NOT_SINGLEPLAYER, Float.NaN);
        }
        if (!config.enabled || !config.autoMovement || !config.survivalPriority) {
            return new Status(Decision.STOP, Reason.DISABLED, Float.NaN);
        }

        Vec3 eyes = player.position();
        TerrainScanner.Risk standing = TerrainScanner.standingRisk(minecraft.level, eyes);
        boolean swimming = TerrainScanner.isInWater(minecraft.level, eyes);

        if (standing == TerrainScanner.Risk.LAVA) {
            return new Status(Decision.RETREAT, Reason.LAVA_AHEAD, safeHeading(minecraft, desiredHeading));
        }

        if (config.retreatAtLowHealth && player.getHealth() <= config.minimumHealth) {
            return new Status(Decision.RETREAT, Reason.LOW_HEALTH, safeHeading(minecraft, desiredHeading));
        }

        if (swimming) {
            if (config.avoidWater) {
                Vec3 land = TerrainScanner.nearestLand(minecraft.level, eyes, 6);
                if (land == null) {
                    return new Status(Decision.HOLD, Reason.IN_WATER, Float.NaN);
                }
                float toLand = headingTo(player.position(), land);
                return new Status(Decision.PROCEED, Reason.IN_WATER, toLand);
            }
            return PROCEED;
        }

        if (Float.isNaN(desiredHeading)) {
            return PROCEED;
        }

        TerrainScanner.Risk ahead = TerrainScanner.scanHeading(minecraft.level, eyes, desiredHeading);
        if (ahead == TerrainScanner.Risk.SAFE) {
            return new Status(Decision.PROCEED, Reason.OK, desiredHeading);
        }

        // Try to route around instead of walking straight into the hazard.
        float[] detours = {18.0F, -18.0F, 35.0F, -35.0F, 55.0F, -55.0F, 80.0F, -80.0F};
        for (float detour : detours) {
            float candidate = desiredHeading + detour;
            TerrainScanner.Risk risk = TerrainScanner.scanHeading(minecraft.level, eyes, candidate);
            if (risk == TerrainScanner.Risk.SAFE) {
                return new Status(Decision.PROCEED, Reason.OK, candidate);
            }
        }

        Reason reason = switch (ahead) {
            case LAVA -> config.avoidLava ? Reason.LAVA_AHEAD : Reason.OK;
            case WATER -> config.avoidWater ? Reason.WATER_AHEAD : Reason.OK;
            case CLIFF -> config.avoidCliffs ? Reason.CLIFF_AHEAD : Reason.OK;
            case HAZARD -> Reason.HAZARD_AHEAD;
            default -> Reason.NO_ROUTE;
        };
        if (config.avoidLava && ahead == TerrainScanner.Risk.LAVA) {
            return new Status(Decision.RETREAT, reason, safeHeading(minecraft, desiredHeading));
        }
        if (reason == Reason.OK) {
            return new Status(Decision.PROCEED, Reason.OK, desiredHeading);
        }
        return new Status(Decision.HOLD, reason, Float.NaN);
    }

    private float safeHeading(Minecraft minecraft, float fallback) {
        if (minecraft.player == null || minecraft.level == null) {
            return fallback;
        }
        Vec3 eyes = minecraft.player.position();
        if (TerrainScanner.scanHeading(minecraft.level, eyes, fallback) == TerrainScanner.Risk.SAFE) {
            return fallback;
        }
        for (float detour : new float[]{30.0F, -30.0F, 60.0F, -60.0F, 90.0F, -90.0F, 150.0F, -150.0F, 180.0F}) {
            float candidate = (Float.isNaN(fallback) ? 0.0F : fallback) + detour;
            if (TerrainScanner.scanHeading(minecraft.level, eyes, candidate) == TerrainScanner.Risk.SAFE) {
                return candidate;
            }
        }
        return Float.NaN;
    }

    /** Compass heading from {@code from} towards {@code to}, in Minecraft yaw degrees. */
    public static float headingTo(Vec3 from, Vec3 to) {
        double dx = to.x - from.x;
        double dz = to.z - from.z;
        return (float) (Math.toDegrees(Math.atan2(dz, dx)) - 90.0D);
    }
}
