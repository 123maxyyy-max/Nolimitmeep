package dev.mobassist;

import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;

/**
 * Drawing primitives and palette for the NoLimitMeeps Aura interface.
 *
 * <p>Ported to the Minecraft 26.2 GUI API: {@code GuiGraphics} no longer exists and is replaced by
 * {@link GuiGraphicsExtractor}, whose text entry point is {@code text(...)} rather than
 * {@code drawString(...)}. Everything here uses only {@link GuiGraphicsExtractor#fill} and
 * {@code text}, so the look does not depend on any render-pipeline revision. Rounded corners are
 * built from plain rectangles.</p>
 */
public final class UiTheme {

    // Palette: deep neutral surfaces with a single mint accent.
    public static final int BACKDROP = 0xC8060A12;
    public static final int PANEL = 0xF20E1420;
    public static final int PANEL_ALT = 0xFF121A28;
    public static final int CARD = 0xFF161F30;
    public static final int CARD_HOVER = 0xFF1C2739;
    public static final int BORDER = 0xFF243149;
    public static final int BORDER_SOFT = 0xFF1B2436;

    public static final int ACCENT = 0xFF4AE3A0;
    public static final int ACCENT_DIM = 0xFF2A8F68;
    public static final int ACCENT_SOFT = 0x334AE3A0;
    public static final int WARN = 0xFFFFB454;
    public static final int DANGER = 0xFFFF6B6B;

    public static final int TEXT = 0xFFEDF2F7;
    public static final int TEXT_DIM = 0xFF93A1B5;
    public static final int TEXT_MUTED = 0xFF6B7A90;
    public static final int TEXT_ON_ACCENT = 0xFF06120C;

    private UiTheme() {
    }

    /** Filled rectangle with circular corners approximated by per-row insets. */
    public static void roundedFill(GuiGraphicsExtractor graphics, int x, int y, int width, int height,
                                   int radius, int color) {
        if (width <= 0 || height <= 0) {
            return;
        }
        int r = Math.max(0, Math.min(radius, Math.min(width, height) / 2));
        if (r == 0) {
            graphics.fill(x, y, x + width, y + height, color);
            return;
        }
        graphics.fill(x + r, y, x + width - r, y + height, color);
        graphics.fill(x, y + r, x + r, y + height - r, color);
        graphics.fill(x + width - r, y + r, x + width, y + height - r, color);
        for (int row = 0; row < r; row++) {
            double dy = r - row - 0.5D;
            int inset = r - (int) Math.round(Math.sqrt(Math.max(0.0D, r * r - dy * dy)));
            int topY = y + row;
            int bottomY = y + height - 1 - row;
            graphics.fill(x + inset, topY, x + width - inset, topY + 1, color);
            graphics.fill(x + inset, bottomY, x + width - inset, bottomY + 1, color);
        }
    }

    /** Rounded panel with a 1 px border. */
    public static void panel(GuiGraphicsExtractor graphics, int x, int y, int width, int height, int radius,
                             int fill, int border) {
        roundedFill(graphics, x, y, width, height, radius, border);
        roundedFill(graphics, x + 1, y + 1, width - 2, height - 2, Math.max(0, radius - 1), fill);
    }

    /** 1 px outline. */
    public static void outline(GuiGraphicsExtractor graphics, int x, int y, int width, int height, int color) {
        graphics.fill(x, y, x + width, y + 1, color);
        graphics.fill(x, y + height - 1, x + width, y + height, color);
        graphics.fill(x, y + 1, x + 1, y + height - 1, color);
        graphics.fill(x + width - 1, y + 1, x + width, y + height - 1, color);
    }

    public static void hoverWash(GuiGraphicsExtractor graphics, int x, int y, int width, int height, boolean hovered) {
        if (hovered) {
            roundedFill(graphics, x, y, width, height, 4, 0x1AFFFFFF);
        }
    }

    /** Section label: small caps look, muted, with a leading accent bar. */
    public static void sectionLabel(GuiGraphicsExtractor graphics, Font font, String text, int x, int y) {
        graphics.fill(x, y, x + 2, y + 8, ACCENT);
        drawText(graphics, font, text.toUpperCase(), x + 7, y, TEXT_MUTED, false);
    }

    /** 26.2 text entry point. */
    public static void drawText(GuiGraphicsExtractor graphics, Font font, String text,
                                int x, int y, int color, boolean shadow) {
        graphics.text(font, text, x, y, color, shadow);
    }

    public static void drawRight(GuiGraphicsExtractor graphics, Font font, String text,
                                 int right, int y, int color, boolean shadow) {
        graphics.text(font, text, right - font.width(text), y, color, shadow);
    }

    public static int mix(int a, int b, float t) {
        float clamped = Math.max(0.0F, Math.min(1.0F, t));
        int aa = (a >>> 24) & 0xFF;
        int ar = (a >> 16) & 0xFF;
        int ag = (a >> 8) & 0xFF;
        int ab = a & 0xFF;
        int ba = (b >>> 24) & 0xFF;
        int br = (b >> 16) & 0xFF;
        int bg = (b >> 8) & 0xFF;
        int bb = b & 0xFF;
        int ca = Math.round(aa + (ba - aa) * clamped);
        int cr = Math.round(ar + (br - ar) * clamped);
        int cg = Math.round(ag + (bg - ag) * clamped);
        int cb = Math.round(ab + (bb - ab) * clamped);
        return (ca << 24) | (cr << 16) | (cg << 8) | cb;
    }

    public static int withAlpha(int color, int alpha) {
        return ((alpha & 0xFF) << 24) | (color & 0x00FFFFFF);
    }

    /** Formats a distance the way the HUD and GUI show it. */
    public static String formatDistance(double blocks) {
        if (!Double.isFinite(blocks) || blocks < 0) {
            return "--";
        }
        return String.format("%.1f m", blocks);
    }

    public static String formatHeight(double blocks) {
        return String.format("%.2f", blocks);
    }
}
