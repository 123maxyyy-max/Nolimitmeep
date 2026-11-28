package dev.mobassist;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.fabricmc.loader.api.FabricLoader;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;

/**
 * Persistent NoLimitMeeps Aura configuration, stored at
 * {@code <gamedir>/config/nolimitmeepsaura.json}.
 *
 * <p>Loading is tree based: every field is read on its own and falls back to the documented default,
 * so truncated JSON, hand edits, wrong types or missing keys can never break start-up. Values are
 * clamped by {@link #normalize()} after every load. Every setter persists immediately.</p>
 */
public final class MobAssistConfig {

    public static final String FILE_NAME = "nolimitmeepsaura.json";
    /** Old name, read once and migrated so upgrading keeps existing settings. */
    public static final String LEGACY_FILE_NAME = "mobassist.json";

    public static final double MIN_HEIGHT_LOWER_BOUND = 0.5D;
    public static final double MIN_HEIGHT_UPPER_BOUND = 4.0D;
    public static final double DEFAULT_MINIMUM_HEIGHT = 1.3D;

    public static final float MIN_HEALTH_LOWER_BOUND = 1.0F;
    public static final float MIN_HEALTH_UPPER_BOUND = 20.0F;
    public static final float DEFAULT_MINIMUM_HEALTH = 6.0F;

    public static final float HUD_SCALE_LOWER_BOUND = 0.5F;
    public static final float HUD_SCALE_UPPER_BOUND = 1.75F;

    private static final Logger LOGGER = LoggerFactory.getLogger("NoLimitMeepsAura/Config");
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();

    private static MobAssistConfig instance;

    // ---- master / detection
    /** Master switch: K keybind or the GUI status header. */
    public boolean enabled = true;
    /** Detection toggle: when off, nothing is tracked but the mod stays enabled. */
    public boolean mobDetection = true;
    /** Players are never targets. The flag is persisted for GUI parity and always enforced. */
    public boolean ignorePlayers = true;
    /** Minimum real bounding-box height (blocks) for an entity to become a target. */
    public double minimumHeight = DEFAULT_MINIMUM_HEIGHT;
    /** Detection radius in blocks. */
    public double detectionRange = 32.0D;

    // ---- visuals
    public boolean showIndicator = true;
    public boolean showLine = true;
    public boolean detectHitboxes = true;
    public boolean showKills = true;
    public boolean showHud = true;
    public float hudScale = 1.0F;
    public int hudOffsetX = 6;
    public int hudOffsetY = 6;

    // ---- automation / survival
    public boolean autoMovement = true;
    /**
     * Opt-in: allow automated movement on a multiplayer connection.
     *
     * <p>Intended for a dev/test server you own or are authorised to test on. On servers you do
     * not control, client-side automation is very likely against the rules. MobAssist makes no
     * attempt to hide what it does from the server.</p>
     */
    public boolean allowMultiplayer = false;
    public boolean survivalPriority = true;
    public boolean avoidWater = true;
    public boolean avoidLava = true;
    public boolean avoidCliffs = true;
    public boolean retreatAtLowHealth = true;
    public float minimumHealth = DEFAULT_MINIMUM_HEALTH;

    // ---- stats
    public int kills = 0;

    private MobAssistConfig() {
    }

    public static MobAssistConfig get() {
        if (instance == null) {
            instance = load();
        }
        return instance;
    }

    public static Path configPath() {
        return FabricLoader.getInstance().getConfigDir().resolve(FILE_NAME);
    }

    /** True when detection should run at all (master switch + detection toggle). */
    public boolean detectionActive() {
        return enabled && mobDetection;
    }

    // ------------------------------------------------------------------ load / save

    /** Loads the config; never throws. Corrupt or missing files yield validated defaults. */
    public static MobAssistConfig load() {
        MobAssistConfig config = new MobAssistConfig();
        Path path = configPath();
        Path source = path;

        if (!Files.exists(path)) {
            // Upgrade path: the pre-rename file (config/mobassist.json) is honoured once so a
            // rename never silently resets the player's settings.
            Path legacy = FabricLoader.getInstance().getConfigDir().resolve(LEGACY_FILE_NAME);
            if (Files.exists(legacy)) {
                source = legacy;
                LOGGER.info("Migrating settings from {}", legacy.getFileName());
            } else {
                instance = config;
                config.save();
                return config;
            }
        }
        try {
            String raw = Files.readString(source, StandardCharsets.UTF_8);
            JsonElement root = JsonParser.parseString(raw);
            if (root == null || !root.isJsonObject()) {
                throw new IllegalStateException("root element is not a JSON object");
            }
            config.readJson(root.getAsJsonObject());
            config.normalize();
        } catch (Exception exception) {
            LOGGER.warn("Could not read {} - using defaults ({})", source, exception.toString());
            config = new MobAssistConfig();
        }
        instance = config;
        if (source != path) {
            // Persist under the new name; the legacy file is left untouched as a backup.
            config.save();
        }
        return config;
    }

    /** Writes the current values atomically. Failures are logged, never thrown. */
    public void save() {
        Path path = configPath();
        try {
            Path parent = path.getParent();
            if (parent != null) {
                Files.createDirectories(parent);
            }
            Path temp = path.resolveSibling(FILE_NAME + ".tmp");
            Files.writeString(temp, GSON.toJson(writeJson()), StandardCharsets.UTF_8);
            Files.move(temp, path, StandardCopyOption.REPLACE_EXISTING);
        } catch (IOException exception) {
            LOGGER.error("Could not save {}", path, exception);
        }
    }

    private JsonObject writeJson() {
        JsonObject json = new JsonObject();
        json.addProperty("enabled", enabled);
        json.addProperty("mobDetection", mobDetection);
        json.addProperty("ignorePlayers", ignorePlayers);
        json.addProperty("minimumHeight", minimumHeight);
        json.addProperty("detectionRange", detectionRange);
        json.addProperty("showIndicator", showIndicator);
        json.addProperty("showLine", showLine);
        json.addProperty("detectHitboxes", detectHitboxes);
        json.addProperty("showKills", showKills);
        json.addProperty("showHud", showHud);
        json.addProperty("hudScale", hudScale);
        json.addProperty("hudOffsetX", hudOffsetX);
        json.addProperty("hudOffsetY", hudOffsetY);
        json.addProperty("autoMovement", autoMovement);
        json.addProperty("allowMultiplayer", allowMultiplayer);
        json.addProperty("survivalPriority", survivalPriority);
        json.addProperty("avoidWater", avoidWater);
        json.addProperty("avoidLava", avoidLava);
        json.addProperty("avoidCliffs", avoidCliffs);
        json.addProperty("retreatAtLowHealth", retreatAtLowHealth);
        json.addProperty("minimumHealth", minimumHealth);
        json.addProperty("kills", kills);
        return json;
    }

    private void readJson(JsonObject json) {
        enabled = bool(json, "enabled", enabled);
        mobDetection = bool(json, "mobDetection", mobDetection);
        ignorePlayers = true;
        minimumHeight = number(json, "minimumHeight", minimumHeight);
        detectionRange = number(json, "detectionRange", detectionRange);
        showIndicator = bool(json, "showIndicator", showIndicator);
        showLine = bool(json, "showLine", showLine);
        detectHitboxes = bool(json, "detectHitboxes", detectHitboxes);
        showKills = bool(json, "showKills", showKills);
        showHud = bool(json, "showHud", showHud);
        hudScale = (float) number(json, "hudScale", hudScale);
        hudOffsetX = (int) Math.round(number(json, "hudOffsetX", hudOffsetX));
        hudOffsetY = (int) Math.round(number(json, "hudOffsetY", hudOffsetY));
        autoMovement = bool(json, "autoMovement", autoMovement);
        allowMultiplayer = bool(json, "allowMultiplayer", allowMultiplayer);
        survivalPriority = bool(json, "survivalPriority", survivalPriority);
        avoidWater = bool(json, "avoidWater", avoidWater);
        avoidLava = bool(json, "avoidLava", avoidLava);
        avoidCliffs = bool(json, "avoidCliffs", avoidCliffs);
        retreatAtLowHealth = bool(json, "retreatAtLowHealth", retreatAtLowHealth);
        minimumHealth = (float) number(json, "minimumHealth", minimumHealth);
        kills = (int) Math.round(number(json, "kills", kills));
    }

    private static boolean bool(JsonObject json, String key, boolean fallback) {
        JsonElement element = json.get(key);
        if (element == null || !element.isJsonPrimitive() || !element.getAsJsonPrimitive().isBoolean()) {
            return fallback;
        }
        return element.getAsBoolean();
    }

    private static double number(JsonObject json, String key, double fallback) {
        JsonElement element = json.get(key);
        if (element == null || !element.isJsonPrimitive() || !element.getAsJsonPrimitive().isNumber()) {
            return fallback;
        }
        double value = element.getAsDouble();
        return Double.isFinite(value) ? value : fallback;
    }

    /** Clamps every value into range; safe to call repeatedly. */
    public void normalize() {
        minimumHeight = clamp(minimumHeight, MIN_HEIGHT_LOWER_BOUND, MIN_HEIGHT_UPPER_BOUND);
        minimumHealth = (float) clamp(minimumHealth, MIN_HEALTH_LOWER_BOUND, MIN_HEALTH_UPPER_BOUND);
        hudScale = (float) clamp(hudScale, HUD_SCALE_LOWER_BOUND, HUD_SCALE_UPPER_BOUND);
        detectionRange = clamp(detectionRange, 8.0D, 96.0D);
        hudOffsetX = (int) clamp(hudOffsetX, 0, 400);
        hudOffsetY = (int) clamp(hudOffsetY, 0, 400);
        if (kills < 0) {
            kills = 0;
        }
        ignorePlayers = true;
    }

    public static double clamp(double value, double min, double max) {
        if (!Double.isFinite(value)) {
            return min;
        }
        return Math.max(min, Math.min(max, value));
    }

    // ------------------------------------------------------------------ setters (persist immediately)

    public void setEnabled(boolean value) {
        enabled = value;
        save();
    }

    public void toggleEnabled() {
        setEnabled(!enabled);
    }

    public void setMobDetection(boolean value) {
        mobDetection = value;
        save();
    }

    public void setIgnorePlayers(boolean value) {
        ignorePlayers = true;
        save();
    }

    public void setMinimumHeight(double value) {
        minimumHeight = clamp(value, MIN_HEIGHT_LOWER_BOUND, MIN_HEIGHT_UPPER_BOUND);
        save();
    }

    public void setDetectionRange(double value) {
        detectionRange = clamp(value, 8.0D, 96.0D);
        save();
    }

    public void setShowIndicator(boolean value) {
        showIndicator = value;
        save();
    }

    public void setShowLine(boolean value) {
        showLine = value;
        save();
    }

    public void setDetectHitboxes(boolean value) {
        detectHitboxes = value;
        save();
    }

    public void setShowKills(boolean value) {
        showKills = value;
        save();
    }

    public void setShowHud(boolean value) {
        showHud = value;
        save();
    }

    public void setHudScale(float value) {
        hudScale = (float) clamp(value, HUD_SCALE_LOWER_BOUND, HUD_SCALE_UPPER_BOUND);
        save();
    }

    public void setAutoMovement(boolean value) {
        autoMovement = value;
        save();
    }

    public void setAllowMultiplayer(boolean value) {
        allowMultiplayer = value;
        save();
    }

    public void setSurvivalPriority(boolean value) {
        survivalPriority = value;
        save();
    }

    public void setAvoidWater(boolean value) {
        avoidWater = value;
        save();
    }

    public void setAvoidLava(boolean value) {
        avoidLava = value;
        save();
    }

    public void setAvoidCliffs(boolean value) {
        avoidCliffs = value;
        save();
    }

    public void setRetreatAtLowHealth(boolean value) {
        retreatAtLowHealth = value;
        save();
    }

    public void setMinimumHealth(float value) {
        minimumHealth = (float) clamp(value, MIN_HEALTH_LOWER_BOUND, MIN_HEALTH_UPPER_BOUND);
        save();
    }

    public void setKills(int value) {
        kills = Math.max(0, value);
        save();
    }

    public void incrementKills() {
        kills = Math.max(0, kills) + 1;
        save();
    }
}
