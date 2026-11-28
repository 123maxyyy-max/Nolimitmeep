package dev.mobassist;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.world.entity.LivingEntity;

/**
 * The NoLimitMeeps Aura HUD card.
 *
 * <p>26.2 migration: the HUD callback now hands out a {@link GuiGraphicsExtractor} instead of the
 * removed {@code GuiGraphics}, and text is drawn with {@code graphics.text(font, ...)} rather than
 * {@code drawString}.</p>
 *
 * <p>Compact, configurable, and drawn with 2D primitives only. The scale setting is applied by
 * arithmetic on the coordinates (not by mutating a pose matrix). It sits in the top-left corner by
 * default and never overlaps the hotbar, the crosshair or the vanilla status bars.</p>
 */
public final class MobAssistHud {

    // Wide enough for "NoLimitMeeps Aura" plus the state label ("NO SCAN") without overlap.
    private static final int BASE_WIDTH = 196;
    private static final int PADDING = 7;

    private MobAssistHud() {
    }

    public static void render(GuiGraphicsExtractor graphics) {
        Minecraft minecraft = Minecraft.getInstance();
        MobAssistConfig config = MobAssist.config();
        MobTracker tracker = MobAssist.tracker();
        if (tracker == null || !config.showHud || minecraft.player == null) {
            return;
        }
        if (minecraft.options.hideGui) {
            return;
        }
        if (!config.enabled && !tracker.hasTarget()) {
            return;
        }

        float scale = config.hudScale;
        int rows = 4 + (config.showKills ? 1 : 0);
        int width = scaled(BASE_WIDTH, scale);
        int height = scaled(22 + rows * 11 + 4, scale);
        int x = config.hudOffsetX;
        int y = config.hudOffsetY;

        UiTheme.panel(graphics, x, y, width, height, scaled(6, scale), UiTheme.PANEL, UiTheme.BORDER);

        Font font = minecraft.font;
        int pad = scaled(PADDING, scale);
        int lineHeight = scaled(11, scale);
        int textY = y + scaled(7, scale);

        boolean active = config.enabled;
        int dot = active ? UiTheme.ACCENT : UiTheme.TEXT_MUTED;
        UiTheme.roundedFill(graphics, x + pad, textY + scaled(1, scale), scaled(7, scale), scaled(7, scale),
                scaled(4, scale), dot);
        graphics.text(font, "NoLimitMeeps Aura", x + pad + scaled(12, scale), textY, UiTheme.TEXT, false);

        String state = active ? (config.mobDetection ? "ON" : "NO SCAN") : "OFF";
        int stateColor = active && config.mobDetection ? UiTheme.ACCENT : UiTheme.TEXT_MUTED;
        graphics.text(font, state, x + width - pad - font.width(state), textY, stateColor, false);

        int dividerY = textY + scaled(12, scale);
        graphics.fill(x + pad, dividerY, x + width - pad, dividerY + 1, UiTheme.BORDER_SOFT);

        LivingEntity target = tracker.hasTarget() ? tracker.target() : null;
        int rowY = dividerY + scaled(5, scale);

        String head = target == null ? "No target" : target.getName().getString();
        graphics.text(font, trim(font, head, width - pad * 2 - scaled(38, scale)),
                x + pad, rowY, target == null ? UiTheme.TEXT_MUTED : UiTheme.TEXT, false);
        if (target != null) {
            String distance = String.format("%.1f m", tracker.distance());
            graphics.text(font, distance, x + width - pad - font.width(distance), rowY,
                    UiTheme.ACCENT, false);
        }
        rowY += lineHeight;

        String minimum = "min h " + String.format("%.2f", config.minimumHeight) + " m";
        graphics.text(font, minimum, x + pad, rowY, UiTheme.TEXT_MUTED, false);
        if (target != null) {
            String boxHeight = "h " + String.format("%.2f", tracker.targetHeight());
            graphics.text(font, boxHeight, x + width - pad - font.width(boxHeight), rowY,
                    UiTheme.TEXT_MUTED, false);
        }
        rowY += lineHeight;

        if (config.showKills) {
            graphics.text(font, "Kills", x + pad, rowY, UiTheme.TEXT_DIM, false);
            String kills = Integer.toString(config.kills);
            graphics.text(font, kills, x + width - pad - font.width(kills), rowY, UiTheme.TEXT, false);
            rowY += lineHeight;
        }

        String move = config.autoMovement ? "Auto move" : "Manual";
        graphics.text(font, move, x + pad, rowY, UiTheme.TEXT_DIM, false);
        SafetySystem.Reason reason = MobAssist.lastReason();
        String reasonLabel = config.autoMovement ? shortReason(reason) : "off";
        int reasonColor = config.autoMovement ? reasonColor(reason) : UiTheme.TEXT_MUTED;
        String trimmed = trim(font, reasonLabel, width - pad * 2 - scaled(62, scale));
        graphics.text(font, trimmed, x + width - pad - font.width(trimmed), rowY, reasonColor, false);
        rowY += lineHeight;

        String hazards = hazardLine(config);
        if (!hazards.isEmpty()) {
            graphics.text(font, hazards, x + pad, rowY, UiTheme.TEXT_MUTED, false);
        }
    }

    private static String hazardLine(MobAssistConfig config) {
        StringBuilder builder = new StringBuilder("Avoid");
        if (config.avoidWater) {
            builder.append(" water");
        }
        if (config.avoidLava) {
            builder.append(builder.length() > 5 ? " ·" : "").append(" lava");
        }
        if (config.avoidCliffs) {
            builder.append(builder.length() > 5 ? " ·" : "").append(" cliffs");
        }
        return builder.length() == 5 ? "" : builder.toString();
    }

    private static int scaled(int value, float scale) {
        return Math.max(1, Math.round(value * scale));
    }

    private static String shortReason(SafetySystem.Reason reason) {
        if (reason == null) {
            return "idle";
        }
        return switch (reason) {
            case OK -> "moving";
            case NO_TARGET -> "idle";
            case LOW_HEALTH -> "retreat";
            case WATER_AHEAD, IN_WATER -> "water";
            case LAVA_AHEAD -> "lava";
            case CLIFF_AHEAD -> "cliff";
            case HAZARD_AHEAD -> "hazard";
            case NO_ROUTE -> "blocked";
            case NOT_SINGLEPLAYER -> "MP blocked";
            default -> "idle";
        };
    }

    private static int reasonColor(SafetySystem.Reason reason) {
        if (reason == null) {
            return UiTheme.TEXT_MUTED;
        }
        return switch (reason) {
            case OK -> UiTheme.ACCENT;
            case LOW_HEALTH, LAVA_AHEAD -> UiTheme.DANGER;
            case WATER_AHEAD, IN_WATER, CLIFF_AHEAD, HAZARD_AHEAD -> UiTheme.WARN;
            default -> UiTheme.TEXT_MUTED;
        };
    }

    /** Truncates with an ellipsis so the card layout never breaks. */
    private static String trim(Font font, String text, int width) {
        if (font.width(text) <= width) {
            return text;
        }
        String ellipsis = "...";
        int budget = width - font.width(ellipsis);
        if (budget <= 0) {
            return ellipsis;
        }
        StringBuilder builder = new StringBuilder();
        for (int i = 0; i < text.length(); i++) {
            char candidate = text.charAt(i);
            if (font.width(builder.toString() + candidate) > budget) {
                break;
            }
            builder.append(candidate);
        }
        return builder + ellipsis;
    }
}
