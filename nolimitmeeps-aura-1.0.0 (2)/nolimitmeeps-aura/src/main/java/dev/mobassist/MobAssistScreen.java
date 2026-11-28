package dev.mobassist;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;

import java.util.ArrayList;
import java.util.List;

/**
 * The NoLimitMeeps Aura settings screen (default key: I).
 *
 * <p>26.2 migration:
 * <ul>
 *   <li>the draw hook is {@code extractRenderState(GuiGraphicsExtractor, int, int, float)} — the old
 *       {@code render(GuiGraphics, ...)} is gone;</li>
 *   <li>text is drawn with {@code graphics.text(...)};</li>
 *   <li>closing goes through {@code minecraft.gui.setScreen(null)}.</li>
 * </ul>
 *
 * <p>Custom drawn with {@code fill}/{@code text} only, so the look never depends on vanilla widget
 * textures. Each control reads and writes {@link MobAssistConfig} directly, which persists on every
 * change — the GUI can never drift out of sync with the config file.</p>
 *
 * <p>Input is polled from the mouse handler inside the draw pass rather than overriding
 * {@code mouseClicked}. That keeps this class independent of the screen-input event records that
 * change between Minecraft releases; clicks are debounced so a press is never handled twice.</p>
 */
public final class MobAssistScreen extends Screen {

    private static final int PANEL_WIDTH = 424;
    private static final int PAD = 16;
    private static final int ROW_HEIGHT = 21;
    private static final int ROW_GAP = 3;
    private static final int SECTION_BLOCK = 14;
    private static final int SLIDER_HEIGHT = 32;
    private static final int FOOTER_HEIGHT = 36;

    /** 7 toggles + slider in the busier column; drives the panel height. */
    private static final int TALLEST_COLUMN_ROWS = 7;

    /** Computed from the row count so adding a setting can never push a control under the footer. */
    private static final int PANEL_HEIGHT = 46 + SECTION_BLOCK
            + TALLEST_COLUMN_ROWS * (ROW_HEIGHT + ROW_GAP) + 8
            + SLIDER_HEIGHT + FOOTER_HEIGHT + 8;

    /** Columns begin directly under the header band. */
    private static final int COLUMN_TOP = 46;

    private final MobAssistConfig config;
    private final MobTracker tracker;

    private final List<ToggleRow> toggles = new ArrayList<>();
    private final List<SliderRow> sliders = new ArrayList<>();

    private int left;
    private int top;
    private int doneX;
    private int doneY;
    private int doneW;
    private int doneH;

    private boolean leftWasDown;
    private SliderRow activeSlider;

    public MobAssistScreen(MobAssistConfig config, MobTracker tracker) {
        super(Component.literal("NoLimitMeeps Aura"));
        this.config = config;
        this.tracker = tracker;
    }

    // ------------------------------------------------------------------ layout

    @Override
    protected void init() {
        toggles.clear();
        sliders.clear();

        left = Math.max(4, (this.width - PANEL_WIDTH) / 2);
        top = Math.max(4, (this.height - PANEL_HEIGHT) / 2);

        int colWidth = (PANEL_WIDTH - PAD * 2 - 14) / 2;
        int colLeft = left + PAD;
        int colRight = left + PAD + colWidth + 14;

        int y = top + COLUMN_TOP;
        y += SECTION_BLOCK;
        toggle(colLeft, y, colWidth, "Mob Detection", () -> config.mobDetection, v -> config.setMobDetection(v), false);
        y += ROW_HEIGHT + ROW_GAP;
        toggle(colLeft, y, colWidth, "Ignore Players", () -> true, v -> config.setIgnorePlayers(true), true);
        y += ROW_HEIGHT + ROW_GAP;
        toggle(colLeft, y, colWidth, "Hitbox Detection", () -> config.detectHitboxes, v -> config.setDetectHitboxes(v), false);
        y += ROW_HEIGHT + ROW_GAP;
        toggle(colLeft, y, colWidth, "Mob Pointer", () -> config.showIndicator, v -> config.setShowIndicator(v), false);
        y += ROW_HEIGHT + ROW_GAP;
        toggle(colLeft, y, colWidth, "Tracer Line", () -> config.showLine, v -> config.setShowLine(v), false);
        y += ROW_HEIGHT + ROW_GAP;
        toggle(colLeft, y, colWidth, "Kill Counter", () -> config.showKills, v -> config.setShowKills(v), false);
        y += ROW_HEIGHT + 8;
        sliders.add(new SliderRow(colLeft, y, colWidth, "Minimum Height", () -> config.minimumHeight,
                v -> config.setMinimumHeight(v), MobAssistConfig.MIN_HEIGHT_LOWER_BOUND,
                MobAssistConfig.MIN_HEIGHT_UPPER_BOUND, "%.2f m"));

        int ry = top + COLUMN_TOP;
        ry += SECTION_BLOCK;
        toggle(colRight, ry, colWidth, "Auto Movement", () -> config.autoMovement, v -> config.setAutoMovement(v), false);
        ry += ROW_HEIGHT + ROW_GAP;
        toggle(colRight, ry, colWidth, "Allow Multiplayer", () -> config.allowMultiplayer, v -> config.setAllowMultiplayer(v), false);
        ry += ROW_HEIGHT + ROW_GAP;
        toggle(colRight, ry, colWidth, "Survival Priority", () -> config.survivalPriority, v -> config.setSurvivalPriority(v), false);
        ry += ROW_HEIGHT + ROW_GAP;
        toggle(colRight, ry, colWidth, "Avoid Water", () -> config.avoidWater, v -> config.setAvoidWater(v), false);
        ry += ROW_HEIGHT + ROW_GAP;
        toggle(colRight, ry, colWidth, "Avoid Lava", () -> config.avoidLava, v -> config.setAvoidLava(v), false);
        ry += ROW_HEIGHT + ROW_GAP;
        toggle(colRight, ry, colWidth, "Avoid Cliffs", () -> config.avoidCliffs, v -> config.setAvoidCliffs(v), false);
        ry += ROW_HEIGHT + ROW_GAP;
        toggle(colRight, ry, colWidth, "Retreat At Low HP", () -> config.retreatAtLowHealth, v -> config.setRetreatAtLowHealth(v), false);
        ry += ROW_HEIGHT + 8;
        sliders.add(new SliderRow(colRight, ry, colWidth, "Minimum Health", () -> config.minimumHealth,
                v -> config.setMinimumHealth((float) v), MobAssistConfig.MIN_HEALTH_LOWER_BOUND,
                MobAssistConfig.MIN_HEALTH_UPPER_BOUND, "%.0f HP"));

        doneW = 86;
        doneH = 22;
        doneX = left + PANEL_WIDTH - PAD - doneW;
        doneY = top + PANEL_HEIGHT - FOOTER_HEIGHT + 6;
    }

    private void toggle(int x, int y, int width, String label,
                        java.util.function.BooleanSupplier getter,
                        java.util.function.Consumer<Boolean> setter, boolean forced) {
        toggles.add(new ToggleRow(x, y, width, label, getter, setter, forced));
    }

    // ------------------------------------------------------------------ rendering

    @Override
    public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float delta) {
        Font font = this.font;
        pollInput(this.minecraft, mouseX, mouseY);

        graphics.fill(0, 0, this.width, this.height, UiTheme.BACKDROP);
        UiTheme.panel(graphics, left, top, PANEL_WIDTH, PANEL_HEIGHT, 8, UiTheme.PANEL, UiTheme.BORDER);

        // Header band
        graphics.fill(left + 1, top + 1, left + PANEL_WIDTH - 1, top + 46, UiTheme.PANEL_ALT);
        graphics.fill(left + 1, top + 46, left + PANEL_WIDTH - 1, top + 47, UiTheme.BORDER);

        UiTheme.roundedFill(graphics, left + PAD, top + 13, 21, 21, 5, UiTheme.ACCENT_SOFT);
        UiTheme.roundedFill(graphics, left + PAD + 4, top + 17, 13, 13, 3, UiTheme.ACCENT);
        graphics.fill(left + PAD + 9, top + 18, left + PAD + 11, top + 29, UiTheme.PANEL_ALT);

        graphics.text(font, "NoLimitMeeps Aura", left + PAD + 29, top + 13, UiTheme.TEXT, false);
        graphics.text(font, "v" + MobAssist.VERSION + "   client-side  ", left + PAD + 29, top + 25,
                UiTheme.TEXT_MUTED, false);

        boolean active = config.enabled;
        String status = active ? "ACTIVE" : "PAUSED";
        int pillColor = active ? UiTheme.ACCENT : UiTheme.TEXT_MUTED;
        int pillW = font.width(status) + 20;
        int pillX = left + PANEL_WIDTH - PAD - pillW;
        UiTheme.roundedFill(graphics, pillX, top + 14, pillW, 17, 8, UiTheme.withAlpha(pillColor, 0x28));
        graphics.fill(pillX + 9, top + 20, pillX + 13, top + 24, pillColor);
        graphics.text(font, status, pillX + 17, top + 18, pillColor, false);

        UiTheme.sectionLabel(graphics, font, "Detection", left + PAD, top + COLUMN_TOP + 4);
        UiTheme.sectionLabel(graphics, font, "Automation & Survival",
                left + PAD + (PANEL_WIDTH - PAD * 2 - 14) / 2 + 14, top + COLUMN_TOP + 4);

        graphics.fill(left + PANEL_WIDTH / 2, top + COLUMN_TOP + 2, left + PANEL_WIDTH / 2 + 1,
                top + PANEL_HEIGHT - FOOTER_HEIGHT, UiTheme.BORDER_SOFT);

        for (ToggleRow row : toggles) {
            row.render(graphics, font, mouseX, mouseY);
        }
        for (SliderRow row : sliders) {
            row.render(graphics, font, mouseX, mouseY);
        }

        // Footer
        int footerY = top + PANEL_HEIGHT - FOOTER_HEIGHT;
        graphics.fill(left + 1, footerY, left + PANEL_WIDTH - 1, footerY + 1, UiTheme.BORDER_SOFT);

        String target = tracker != null && tracker.hasTarget() ? tracker.targetName() : "no target";
        graphics.text(font, "Tracking: " + target, left + PAD, footerY + 11, UiTheme.TEXT_DIM, false);
        String distance = tracker != null && tracker.hasTarget()
                ? UiTheme.formatDistance(tracker.distance()) : "--";
        graphics.text(font, "Distance " + distance + "    Kills " + config.kills,
                left + PAD, footerY + 22, UiTheme.TEXT_MUTED, false);

        boolean doneHover = mouseX >= doneX && mouseX <= doneX + doneW
                && mouseY >= doneY && mouseY <= doneY + doneH;
        UiTheme.roundedFill(graphics, doneX, doneY, doneW, doneH, 5,
                doneHover ? UiTheme.mix(UiTheme.ACCENT, 0xFFFFFFFF, 0.16F) : UiTheme.ACCENT);
        graphics.text(font, "Done", doneX + (doneW - font.width("Done")) / 2, doneY + 7,
                UiTheme.TEXT_ON_ACCENT, false);
    }

    // ------------------------------------------------------------------ input

    private void pollInput(Minecraft minecraft, int mouseX, int mouseY) {
        if (minecraft == null || minecraft.mouseHandler == null) {
            return;
        }
        boolean down = minecraft.mouseHandler.isLeftPressed();
        if (down && !leftWasDown) {
            handlePress(mouseX, mouseY);
        } else if (down && activeSlider != null) {
            activeSlider.dragTo(mouseX);
        }
        if (!down) {
            activeSlider = null;
            for (SliderRow row : sliders) {
                row.dragging = false;
            }
        }
        leftWasDown = down;
    }

    /** Single entry point for a primary click at GUI coordinates. */
    private void handlePress(double mouseX, double mouseY) {
        for (ToggleRow row : toggles) {
            if (row.contains(mouseX, mouseY)) {
                row.toggle();
                return;
            }
        }
        for (SliderRow row : sliders) {
            if (row.contains(mouseX, mouseY)) {
                row.beginDrag(mouseX);
                activeSlider = row;
                return;
            }
        }
        if (mouseX >= doneX && mouseX <= doneX + doneW && mouseY >= doneY && mouseY <= doneY + doneH) {
            onClose();
        }
    }

    @Override
    public void onClose() {
        config.save();
        if (this.minecraft != null) {
            this.minecraft.gui.setScreen(null);
        }
    }

    /**
     * Keeps the world running behind the panel.
     *
     * <p>No {@code @Override} on purpose: this method has moved between {@code Screen} and
     * {@code ContainerScreen} across releases, and an annotation on a method the superclass does not
     * declare is a hard compile error. Overriding works identically with or without it.</p>
     */
    public boolean isPauseScreen() {
        return false;
    }

    // ------------------------------------------------------------------ widgets

    /** Label plus animated switch; the whole row is clickable. */
    private static final class ToggleRow {
        private final int x;
        private final int y;
        private final int width;
        private final String label;
        private final java.util.function.BooleanSupplier getter;
        private final java.util.function.Consumer<Boolean> setter;
        private final boolean forced;
        private float anim;

        private ToggleRow(int x, int y, int width, String label,
                          java.util.function.BooleanSupplier getter,
                          java.util.function.Consumer<Boolean> setter, boolean forced) {
            this.x = x;
            this.y = y;
            this.width = width;
            this.label = label;
            this.getter = getter;
            this.setter = setter;
            this.forced = forced;
            this.anim = getter.getAsBoolean() ? 1.0F : 0.0F;
        }

        private boolean contains(double mouseX, double mouseY) {
            return mouseX >= x && mouseX <= x + width && mouseY >= y && mouseY <= y + ROW_HEIGHT;
        }

        private void toggle() {
            setter.accept(!getter.getAsBoolean());
        }

        private void render(GuiGraphicsExtractor graphics, Font font, int mouseX, int mouseY) {
            boolean on = getter.getAsBoolean();
            anim += ((on ? 1.0F : 0.0F) - anim) * 0.30F;
            boolean hovered = contains(mouseX, mouseY);

            UiTheme.roundedFill(graphics, x, y + 1, width, ROW_HEIGHT - 2, 4,
                    hovered ? UiTheme.CARD_HOVER : UiTheme.CARD);
            graphics.text(font, label, x + 8, y + 7, on ? UiTheme.TEXT : UiTheme.TEXT_DIM, false);

            int trackW = 24;
            int trackH = 12;
            int trackX = x + width - trackW - 7;
            int trackY = y + (ROW_HEIGHT - trackH) / 2;
            int onColor = forced ? UiTheme.ACCENT_DIM : UiTheme.ACCENT;
            UiTheme.roundedFill(graphics, trackX, trackY, trackW, trackH, 6,
                    UiTheme.mix(0xFF2A3448, onColor, anim));
            int knob = 8;
            int knobX = trackX + 2 + Math.round((trackW - knob - 4) * Mth.clamp(anim, 0.0F, 1.0F));
            UiTheme.roundedFill(graphics, knobX, trackY + 2, knob, knob, 4,
                    on ? UiTheme.TEXT : 0xFF8A99AD);
        }
    }

    /** Label, filled track with knob, live read-out. */
    private static final class SliderRow {
        private final int x;
        private final int y;
        private final int width;
        private final String label;
        private final java.util.function.DoubleSupplier getter;
        private final java.util.function.DoubleConsumer setter;
        private final double min;
        private final double max;
        private final String format;
        private boolean dragging;

        private SliderRow(int x, int y, int width, String label,
                          java.util.function.DoubleSupplier getter,
                          java.util.function.DoubleConsumer setter,
                          double min, double max, String format) {
            this.x = x;
            this.y = y;
            this.width = width;
            this.label = label;
            this.getter = getter;
            this.setter = setter;
            this.min = min;
            this.max = max;
            this.format = format;
        }

        private int trackX() {
            return x + 8;
        }

        private int trackW() {
            return width - 16;
        }

        private int trackY() {
            return y + 20;
        }

        private boolean contains(double mouseX, double mouseY) {
            return mouseX >= x && mouseX <= x + width && mouseY >= y && mouseY <= y + 30;
        }

        private void beginDrag(double mouseX) {
            dragging = true;
            dragTo(mouseX);
        }

        private void dragTo(double mouseX) {
            double t = Mth.clamp((mouseX - trackX()) / (double) Math.max(1, trackW()), 0.0D, 1.0D);
            double value = min + t * (max - min);
            setter.accept(Math.round(value * 20.0D) / 20.0D);
        }

        private void render(GuiGraphicsExtractor graphics, Font font, int mouseX, int mouseY) {
            double value = getter.getAsDouble();
            double t = Mth.clamp((value - min) / (max - min), 0.0D, 1.0D);
            boolean hovered = contains(mouseX, mouseY);

            UiTheme.roundedFill(graphics, x, y, width, 32, 4, hovered ? UiTheme.CARD_HOVER : UiTheme.CARD);
            graphics.text(font, label, x + 8, y + 7, UiTheme.TEXT_DIM, false);
            String readout = String.format(format, value);
            graphics.text(font, readout, x + width - 8 - font.width(readout), y + 7, UiTheme.ACCENT, false);

            int tx = trackX();
            int tw = trackW();
            int ty = trackY();
            UiTheme.roundedFill(graphics, tx, ty, tw, 3, 2, 0xFF2A3448);
            int filled = Math.max(2, (int) Math.round(tw * t));
            UiTheme.roundedFill(graphics, tx, ty, filled, 3, 2, UiTheme.ACCENT);
            UiTheme.roundedFill(graphics, tx + filled - 3, ty - 3, 6, 9, 3,
                    dragging ? UiTheme.mix(UiTheme.ACCENT, 0xFFFFFFFF, 0.3F) : UiTheme.TEXT);
        }
    }
}
