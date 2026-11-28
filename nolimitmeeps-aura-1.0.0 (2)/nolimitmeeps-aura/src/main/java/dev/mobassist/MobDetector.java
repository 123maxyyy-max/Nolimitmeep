package dev.mobassist;

import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * Stateless mob screening - no hardcoded mob names anywhere.
 *
 * <p>Hostility comes from the game's own data:</p>
 * <ul>
 *   <li>{@link Enemy} - the interface every vanilla monster implements, so modded monsters that
 *       extend {@code Monster}/{@code Zombie} style base classes are covered automatically;</li>
 *   <li>or an entity type registered under {@link MobCategory#MONSTER} - covers custom mobs that
 *       only declare a monster spawn category.</li>
 * </ul>
 * <p>Players are rejected before the type is inspected, so a player can never become a target.</p>
 */
public final class MobDetector {

    private MobDetector() {
    }

    /** Search box used for every scan: a cube of the detection range around the viewer. */
    public static AABB searchBox(Entity viewer, double range) {
        return viewer.getBoundingBox().inflate(range, range * 0.6D, range);
    }

    /** Broad-phase candidate list from the level's own spatial index. */
    public static List<Entity> candidates(Level level, Entity viewer, double range) {
        if (level == null || viewer == null) {
            return List.of();
        }
        return level.getEntitiesOfClass(Entity.class, searchBox(viewer, range));
    }

    /** True when the entity is a living, hostile, targetable mob. */
    public static boolean isHostileMob(Entity entity) {
        if (!(entity instanceof LivingEntity living)) {
            return false;
        }
        if (entity instanceof Player) {
            return false;
        }
        if (!living.isAlive() || living.isRemoved() || living.isDeadOrDying()) {
            return false;
        }
        if (living.isSpectator() || living.isInvisible()) {
            return false;
        }
        if (living instanceof Enemy) {
            return true;
        }
        return living.getType().getCategory() == MobCategory.MONSTER;
    }

    /** The entity's real bounding box, straight from the game. */
    public static AABB hitboxOf(Entity entity) {
        return entity.getBoundingBox();
    }

    /** Real bounding-box height in blocks (Y extent) - not the model, not the name. */
    public static double boundingHeight(Entity entity) {
        AABB box = entity.getBoundingBox();
        double height = box.maxY - box.minY;
        return height > 0.0D ? height : entity.getBbHeight();
    }

    /** Applies the hostile, height and range filters. */
    public static boolean isEligible(Entity entity, Entity viewer, MobAssistConfig config) {
        if (viewer == null || !config.detectionActive() || !isHostileMob(entity)) {
            return false;
        }
        if (boundingHeight(entity) < config.minimumHeight) {
            return false;
        }
        double range = config.detectionRange;
        return entity.distanceToSqr(viewer) <= range * range;
    }

    /** Every eligible mob in the level, nearest first. */
    public static List<LivingEntity> collect(Level level, Entity viewer, MobAssistConfig config) {
        List<LivingEntity> result = new ArrayList<>();
        if (!config.detectionActive()) {
            return result;
        }
        for (Entity entity : candidates(level, viewer, config.detectionRange)) {
            if (entity instanceof LivingEntity living && isEligible(living, viewer, config)) {
                result.add(living);
            }
        }
        result.sort(Comparator.comparingDouble(entity -> entity.distanceToSqr(viewer)));
        return result;
    }

    /** Nearest eligible mob, or {@code null} when none is in range. */
    public static LivingEntity nearest(Level level, Entity viewer, MobAssistConfig config) {
        LivingEntity best = null;
        double bestDistance = Double.MAX_VALUE;
        if (!config.detectionActive()) {
            return null;
        }
        for (Entity entity : candidates(level, viewer, config.detectionRange)) {
            if (!(entity instanceof LivingEntity living)) {
                continue;
            }
            double distance = entity.distanceToSqr(viewer);
            if (distance >= bestDistance || distance > config.detectionRange * config.detectionRange) {
                continue;
            }
            if (isEligible(living, viewer, config)) {
                best = living;
                bestDistance = distance;
            }
        }
        return best;
    }
}
