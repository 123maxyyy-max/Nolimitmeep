package dev.mobassist;

import net.fabricmc.api.ModInitializer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Shared, loader-side entry point and runtime state holder.
 *
 * <p>NoLimitMeeps Aura is client side only; this initializer exists so the mod id, logger and the
 * single source of truth for runtime state are available to the client initializer, the renderer and
 * the HUD without static-initialisation order problems.</p>
 */
public final class MobAssist implements ModInitializer {

    public static final String MOD_ID = "nolimitmeepsaura";
    public static final String MOD_NAME = "NoLimitMeeps Aura";
    public static final String VERSION = "1.0.0";
    public static final Logger LOGGER = LoggerFactory.getLogger(MOD_NAME);

    private static MobAssistConfig config;
    private static MobTracker tracker;
    private static SafetySystem safety;
    private static MovementController movement;
    private static SafetySystem.Reason lastReason = SafetySystem.Reason.DISABLED;

    @Override
    public void onInitialize() {
        // Keep the loader entry point side-effect free: everything happens client side.
        LOGGER.info("{} {} loaded (client-side mod)", MOD_NAME, VERSION);
    }

    public static MobAssistConfig config() {
        if (config == null) {
            config = MobAssistConfig.get();
        }
        return config;
    }

    public static MobTracker tracker() {
        return tracker;
    }

    public static void setTracker(MobTracker value) {
        tracker = value;
    }

    public static SafetySystem safety() {
        return safety;
    }

    public static void setSafety(SafetySystem value) {
        safety = value;
    }

    public static MovementController movement() {
        return movement;
    }

    public static void setMovement(MovementController value) {
        movement = value;
    }

    public static SafetySystem.Reason lastReason() {
        return lastReason;
    }

    public static void setLastReason(SafetySystem.Reason reason) {
        lastReason = reason == null ? SafetySystem.Reason.DISABLED : reason;
    }
}
