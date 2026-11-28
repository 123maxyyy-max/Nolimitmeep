package dev.mobassist;

import net.minecraft.client.Minecraft;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.AABB;

import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;

/**
 * Temporal layer on top of {@link MobDetector}: decides what is "the" current target, smooths its
 * distance and aim, keeps a short grace window so a mob briefly leaving range does not make the HUD
 * flicker, and maintains the kill counter.
 */
public final class MobTracker {

    /** Ticks a lost target stays displayed before it is dropped. */
    private static final int LOST_GRACE_TICKS = 20;
    /** A closer mob must beat the current target by this many blocks before we switch. */
    private static final double SWITCH_MARGIN = 1.5D;
    /** Kill counts only mobs that die within this radius (blocks). */
    private static final double KILL_RADIUS = 24.0D;

    private final MobAssistConfig config;
    private final Map<Integer, Float> observedHealth = new HashMap<>();

    private LivingEntity target;
    private int targetId = -1;
    private int ticksSinceSeen;
    private double distance;
    private double smoothedDistance;
    private float aimYaw;
    private float aimPitch;
    private boolean aimReady;
    private int killsSinceJoin;

    public MobTracker(MobAssistConfig config) {
        this.config = config;
    }

    // ------------------------------------------------------------------ update

    public void tick(Minecraft minecraft) {
        if (minecraft.level == null || minecraft.player == null || !config.detectionActive()) {
            clear();
            return;
        }
        Player player = minecraft.player;
        trackKills(minecraft, player);

        LivingEntity nearest = MobDetector.nearest(minecraft.level, player, config);
        if (nearest == null) {
            ticksSinceSeen++;
            if (target != null && (ticksSinceSeen > LOST_GRACE_TICKS || !target.isAlive()
                    || target.isRemoved() || target.level() != minecraft.level)) {
                clearTarget();
            }
            if (target != null) {
                smoothedDistance += 0.05D;
            }
            return;
        }

        boolean needAdopt = target == null || !target.isAlive() || target.isRemoved()
                || target.level() != minecraft.level;
        if (!needAdopt && nearest.getId() != targetId) {
            needAdopt = nearest.distanceTo(player) + SWITCH_MARGIN < target.distanceTo(player);
        }
        if (needAdopt) {
            adopt(nearest, player);
        }

        ticksSinceSeen = 0;
        distance = target.distanceTo(player);
        if (smoothedDistance <= 0.0D || Math.abs(smoothedDistance - distance) > 6.0D) {
            smoothedDistance = distance;
        } else {
            smoothedDistance += (distance - smoothedDistance) * 0.25D;
        }
        updateAim(player);
    }

    private void adopt(LivingEntity mob, Player player) {
        target = mob;
        targetId = mob.getId();
        ticksSinceSeen = 0;
        distance = mob.distanceTo(player);
        smoothedDistance = distance;
        aimReady = false;
        observedHealth.put(targetId, mob.getHealth());
    }

    /**
     * Kill heuristic: a mob we have been watching drops to zero health (or disappears) inside the
     * radius. This runs client side, so it is intentionally conservative.
     */
    private void trackKills(Minecraft minecraft, Player player) {
        if (minecraft.level == null) {
            return;
        }
        Iterator<Map.Entry<Integer, Float>> iterator = observedHealth.entrySet().iterator();
        while (iterator.hasNext()) {
            Map.Entry<Integer, Float> entry = iterator.next();
            LivingEntity entity = find(minecraft, entry.getKey());
            if (entity == null || entity.isRemoved()) {
                iterator.remove();
                if (entry.getKey() == targetId) {
                    countKill();
                }
                continue;
            }
            float previous = entry.getValue();
            float current = entity.getHealth();
            if (current <= 0.0F || entity.isDeadOrDying()) {
                if (entity.distanceTo(player) <= KILL_RADIUS) {
                    countKill();
                }
                iterator.remove();
                continue;
            }
            if (current < previous) {
                entry.setValue(current);
            }
        }
        if (target != null) {
            observedHealth.putIfAbsent(target.getId(), target.getHealth());
        }
    }

    /**
     * Finds a living entity by id using the level's own spatial index.
     *
     * <p>Deliberately uses {@code getEntitiesOfClass} over a bounded box rather than a raw render-list
     * accessor: the spatial lookup is the long-stable public API, and the kill heuristic only ever
     * cares about entities near the player anyway ({@link #KILL_RADIUS}).</p>
     */
    private LivingEntity find(Minecraft minecraft, int id) {
        if (minecraft.level == null || minecraft.player == null) {
            return null;
        }
        AABB search = minecraft.player.getBoundingBox().inflate(KILL_RADIUS);
        for (LivingEntity living : minecraft.level.getEntitiesOfClass(LivingEntity.class, search)) {
            if (living.getId() == id) {
                return living;
            }
        }
        return null;
    }

    private void countKill() {
        killsSinceJoin++;
        config.incrementKills();
    }

    private void updateAim(Player player) {
        if (target == null) {
            return;
        }
        double dx = target.getX() - player.getX();
        double dz = target.getZ() - player.getZ();
        double dy = (target.getY() + target.getBbHeight() * 0.6D) - (player.getY() + player.getEyeHeight());
        double horizontal = Math.sqrt(dx * dx + dz * dz);

        float desiredYaw = (float) (Math.toDegrees(Math.atan2(dz, dx)) - 90.0D);
        float desiredPitch = (float) -Math.toDegrees(Math.atan2(dy, Math.max(horizontal, 0.01D)));

        if (!aimReady) {
            aimYaw = desiredYaw;
            aimPitch = desiredPitch;
            aimReady = true;
            return;
        }
        aimYaw += net.minecraft.util.Mth.wrapDegrees(desiredYaw - aimYaw) * 0.35F;
        aimPitch += (desiredPitch - aimPitch) * 0.35F;
    }

    public void clearTarget() {
        target = null;
        targetId = -1;
        ticksSinceSeen = LOST_GRACE_TICKS + 1;
        smoothedDistance = 0.0D;
        aimReady = false;
    }

    /** Full reset - also called when the world is left. */
    public void clear() {
        clearTarget();
        observedHealth.clear();
    }

    // ------------------------------------------------------------------ accessors

    public LivingEntity target() {
        return target;
    }

    public int targetId() {
        return targetId;
    }

    public boolean hasTarget() {
        return target != null && target.isAlive() && !target.isRemoved();
    }

    public double distance() {
        return distance;
    }

    public double smoothedDistance() {
        return smoothedDistance;
    }

    public float aimYaw() {
        return aimYaw;
    }

    public float aimPitch() {
        return aimPitch;
    }

    public int killsSinceJoin() {
        return killsSinceJoin;
    }

    public String targetName() {
        if (target == null) {
            return "-";
        }
        return target.getName().getString();
    }

    public String targetRegistryName() {
        if (target == null) {
            return "-";
        }
        var key = BuiltInRegistries.ENTITY_TYPE.getKey(target.getType());
        return key == null ? "-" : key.toString();
    }

    public double targetHeight() {
        return target == null ? 0.0D : MobDetector.boundingHeight(target);
    }
}
