package dev.mobassist;

import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

import java.util.Random;

/**
 * Human-like steering. Runs in single-player by default; on a multiplayer connection it only
 * runs when the player has explicitly enabled {@code allowMultiplayer} (dev/test servers).
 *
 * <p>The controller never snaps the camera onto the mob. Each tick it computes a desired heading,
 * clamps the turn to {@link #MAX_TURN_PER_TICK}, adds a slow sine wobble plus a per-session random
 * offset so no two runs look identical, and occasionally inserts a short pause. Forward input is
 * only pressed while the safety gate returns PROCEED, and it is released the moment it does not.</p>
 *
 * <p>Movement is expressed through the vanilla key mappings, so collisions, step height, hunger and
 * sprint rules keep working exactly as in normal play.</p>
 */
public final class MovementController {

    private static final float MAX_TURN_PER_TICK = 5.5F;
    private static final float MAX_PITCH_PER_TICK = 3.5F;
    private static final double STOP_DISTANCE = 2.6D;
    private static final double SPRINT_DISTANCE = 6.0D;

    private final MobAssistConfig config;
    private final SafetySystem safety;
    private final Random random = new Random();

    private float targetYaw;
    private boolean yawReady;
    private int pauseTicks;
    private int wobbleTicks;
    private float wobbleAmplitude;
    private double wobblePhase;

    private boolean moving;
    private SafetySystem.Reason lastReason = SafetySystem.Reason.DISABLED;

    public MovementController(MobAssistConfig config, SafetySystem safety) {
        this.config = config;
        this.safety = safety;
        reroll();
    }

    private void reroll() {
        wobbleAmplitude = 1.0F + random.nextFloat() * 1.8F;
        wobblePhase = random.nextDouble() * Math.PI * 2.0D;
        wobbleTicks = random.nextInt(90);
    }

    public boolean isMoving() {
        return moving;
    }

    public SafetySystem.Reason lastReason() {
        return lastReason;
    }

    // ------------------------------------------------------------------ tick

    public void tick(Minecraft minecraft, MobTracker tracker) {
        LocalPlayer player = minecraft.player;
        if (player == null || minecraft.level == null || minecraft.options == null) {
            releaseAll(minecraft);
            return;
        }
        LivingEntity target = tracker.target();
        if (target == null || !tracker.hasTarget()) {
            releaseAll(minecraft);
            lastReason = config.detectionActive() ? SafetySystem.Reason.NO_TARGET : SafetySystem.Reason.DISABLED;
            return;
        }

        float desired = SafetySystem.headingTo(player.position(), target.position());
        SafetySystem.Status status = safety.evaluate(minecraft, target, desired);
        lastReason = status.reason();

        switch (status.decision()) {
            case STOP -> releaseAll(minecraft);
            case HOLD -> {
                releaseMovement(minecraft);
                steer(player, desired, target, 0.45F);
            }
            case RETREAT -> {
                releaseMovement(minecraft);
                if (!Float.isNaN(status.heading())) {
                    steer(player, status.heading(), target, 0.8F);
                    press(minecraft, true, false, true);
                }
            }
            case PROCEED -> {
                float heading = Float.isNaN(status.heading()) ? desired : status.heading();
                steer(player, heading, target, 1.0F);

                if (pauseTicks > 0) {
                    pauseTicks--;
                    releaseMovement(minecraft);
                    return;
                }
                if (random.nextInt(240) == 0) {
                    pauseTicks = 4 + random.nextInt(9);
                    releaseMovement(minecraft);
                    return;
                }
                if (player.distanceTo(target) <= STOP_DISTANCE) {
                    releaseMovement(minecraft);
                    return;
                }
                boolean sprint = player.distanceTo(target) > SPRINT_DISTANCE
                        && player.getFoodData().getFoodLevel() > 6
                        && !player.isInWater();
                press(minecraft, true, player.horizontalCollision, sprint);
            }
        }
    }

    // ------------------------------------------------------------------ camera

    private void steer(LocalPlayer player, float heading, LivingEntity target, float weight) {
        wobbleTicks++;
        double dx = target.getX() - player.getX();
        double dz = target.getZ() - player.getZ();
        double dy = (target.getY() + target.getBbHeight() * 0.55D) - (player.getY() + player.getEyeHeight());
        double horizontal = Math.sqrt(dx * dx + dz * dz);

        float wobble = (float) Math.sin((wobbleTicks * 0.045D) + wobblePhase) * wobbleAmplitude;
        float wantYaw = heading + wobble * weight;
        float wantPitch = (float) -Math.toDegrees(Math.atan2(dy, Math.max(horizontal, 0.01D)));
        wantPitch = Mth.clamp(wantPitch + wobble * 0.2F, -60.0F, 60.0F);

        if (!yawReady) {
            targetYaw = player.getYRot();
            yawReady = true;
        }
        float maxStep = MAX_TURN_PER_TICK * weight;
        targetYaw += Mth.clamp(Mth.wrapDegrees(wantYaw - targetYaw), -maxStep, maxStep);
        float nextYaw = player.getYRot() + Mth.clamp(Mth.wrapDegrees(targetYaw - player.getYRot()),
                -maxStep, maxStep);
        applyRotation(player, nextYaw, wantPitch);
    }

    private void applyRotation(LocalPlayer player, float yaw, float pitch) {
        float nextPitch = player.getXRot() + Mth.clamp(pitch - player.getXRot(),
                -MAX_PITCH_PER_TICK, MAX_PITCH_PER_TICK);
        player.setYRot(yaw);
        player.yRotO = yaw;
        player.setYHeadRot(yaw);
        player.setXRot(nextPitch);
        player.xRotO = nextPitch;
    }

    // ------------------------------------------------------------------ input

    private void press(Minecraft minecraft, boolean forward, boolean jump, boolean sprint) {
        minecraft.options.keyUp.setDown(forward);
        minecraft.options.keyJump.setDown(jump);
        minecraft.options.keySprint.setDown(sprint);
        moving = forward;
    }

    private void releaseMovement(Minecraft minecraft) {
        if (minecraft.options == null) {
            return;
        }
        minecraft.options.keyUp.setDown(false);
        minecraft.options.keyJump.setDown(false);
        minecraft.options.keySprint.setDown(false);
        moving = false;
    }

    /** Public so the client tick can force a full stop (leaving a world, disabling the mod). */
    public void releaseAll(Minecraft minecraft) {
        releaseMovement(minecraft);
        yawReady = false;
        pauseTicks = 0;
    }

    /** Unit vector of the heading the controller currently wants to face. */
    public Vec3 lookVector() {
        double radians = Math.toRadians(targetYaw);
        return new Vec3(-Math.sin(radians), 0.0D, Math.cos(radians));
    }
}
