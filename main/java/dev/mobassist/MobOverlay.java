package dev.mobassist;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * Screen-space overlay: projected hitboxes, pointer chevron and tracer.
 *
 * <p>26.2 migration: takes a {@link GuiGraphicsExtractor} (the {@code GuiGraphics} replacement) and
 * draws text with {@code graphics.text(...)} instead of {@code drawString(...)}.</p>
 *
 * <p>Everything is drawn with 2D primitives inside the HUD pass. Instead of submitting 3D line
 * geometry (which depends on vertex-consumer APIs that change between rendering-pipeline revisions),
 * entity boxes are projected with plain trigonometry and drawn as 2D outlines. The result is identical
 * from the player's point of view, resolution independent, and stays valid across Minecraft versions.</p>
 */
public final class MobOverlay {

    private static final int BOX_COLOR = 0x664AE3A0;
    private static final int TARGET_COLOR = 0xCCFFB454;
    private static final int LABEL_COLOR = 0xFFEDF2F7;

    private MobOverlay() {
    }

    /** Projects a world position to screen pixels, or {@code null} when it is behind the camera. */
    public static double[] project(Vec3 world, Minecraft minecraft, double screenX, double screenY) {
        if (minecraft.player == null) {
            return null;
        }
        Vec3 eye = minecraft.player.getEyePosition();
        Vec3 delta = world.subtract(eye);
        if (delta.lengthSqr() < 1.0E-4D) {
            return null;
        }

        // Camera basis. Yaw: forward is (-sin, 0, cos), right is (cos, 0, sin).
        double yawRadians = Math.toRadians(minecraft.player.getYRot());
        double cosYaw = Math.cos(yawRadians);
        double sinYaw = Math.sin(yawRadians);
        double right = delta.x * cosYaw + delta.z * sinYaw;
        double forwardHorizontal = -delta.x * sinYaw + delta.z * cosYaw;

        // Elevation: Minecraft's XRot is positive when looking down.
        double elevation = -Math.toRadians(minecraft.player.getXRot());
        double cosElevation = Math.cos(elevation);
        double sinElevation = Math.sin(elevation);

        double depth = forwardHorizontal * cosElevation + delta.y * sinElevation;
        double vertical = -forwardHorizontal * sinElevation + delta.y * cosElevation;
        if (depth <= 0.05D) {
            return null; // behind the player
        }

        double fov = minecraft.options.fov().get();
        double tanHalf = Math.tan(Math.toRadians(fov) / 2.0D);
        double aspect = screenX / Math.max(1.0D, screenY);

        double ndcX = (right / depth) / (tanHalf * aspect);
        double ndcY = (vertical / depth) / tanHalf;

        double px = (ndcX * 0.5D + 0.5D) * screenX;
        double py = (0.5D - ndcY * 0.5D) * screenY;
        return new double[]{px, py, depth};
    }

    /** Draws the pointer arrow, tracer and projected boxes. Called from the HUD pass. */
    public static void render(GuiGraphicsExtractor graphics, Minecraft minecraft) {
        MobAssistConfig config = MobAssist.config();
        MobTracker tracker = MobAssist.tracker();
        if (tracker == null || !config.detectionActive()) {
            return;
        }
        if (minecraft.options.hideGui || minecraft.player == null) {
            return;
        }

        // Window#getGuiScaledWidth/Height is the long-stable way to get GUI-space size and avoids
        // depending on accessor names that may differ on the GUI graphics object.
        int screenX = minecraft.getWindow().getGuiScaledWidth();
        int screenY = minecraft.getWindow().getGuiScaledHeight();
        double centerX = screenX / 2.0D;
        double centerY = screenY / 2.0D;

        if (config.detectHitboxes) {
            for (LivingEntity mob : MobDetector.collect(minecraft.level, minecraft.player, config)) {
                boolean isTarget = tracker.targetId() == mob.getId();
                drawProjectedBox(graphics, minecraft, mob, screenX, screenY,
                        isTarget ? TARGET_COLOR : BOX_COLOR, isTarget);
            }
        }

        LivingEntity target = tracker.target();
        if (target == null || !tracker.hasTarget()) {
            return;
        }

        double[] screen = project(target.position().add(0.0D, target.getBbHeight() * 0.5D, 0.0D),
                minecraft, screenX, screenY);

        if (config.showLine) {
            drawTracer(graphics, centerX, centerY, screen, screenX, screenY);
        }
        if (config.showIndicator) {
            drawPointer(graphics, minecraft.font, centerX, centerY, screen, screenX, screenY,
                    tracker.targetName(), tracker.smoothedDistance());
        }
    }

    private static void drawProjectedBox(GuiGraphicsExtractor graphics, Minecraft minecraft, LivingEntity mob,
                                        int screenX, int screenY, int color, boolean label) {
        AABB box = MobDetector.hitboxOf(mob);
        double minX = Double.MAX_VALUE;
        double minY = Double.MAX_VALUE;
        double maxX = -Double.MAX_VALUE;
        double maxY = -Double.MAX_VALUE;
        boolean any = false;

        for (int i = 0; i < 8; i++) {
            double x = (i & 1) == 0 ? box.minX : box.maxX;
            double y = (i & 2) == 0 ? box.minY : box.maxY;
            double z = (i & 4) == 0 ? box.minZ : box.maxZ;
            double[] point = project(new Vec3(x, y, z), minecraft, screenX, screenY);
            if (point == null) {
                continue;
            }
            any = true;
            minX = Math.min(minX, point[0]);
            maxX = Math.max(maxX, point[0]);
            minY = Math.min(minY, point[1]);
            maxY = Math.max(maxY, point[1]);
        }
        if (!any) {
            return;
        }
        int left = (int) Math.round(minX);
        int top = (int) Math.round(minY);
        int right = (int) Math.round(maxX);
        int bottom = (int) Math.round(maxY);
        if (right - left < 2 || bottom - top < 2) {
            return;
        }
        // Clamp so boxes partly off-screen still draw their visible edge.
        left = Math.max(0, left);
        top = Math.max(0, top);
        right = Math.min(screenX - 1, right);
        bottom = Math.min(screenY - 1, bottom);

        outlineBox(graphics, left, top, right, bottom, color);

        if (label) {
            Font font = minecraft.font;
            String text = String.format("%s  %.1f m", mob.getName().getString(),
                    minecraft.player == null ? 0.0D : mob.distanceTo(minecraft.player));
            int width = font.width(text) + 6;
            int x = Math.max(2, Math.min(screenX - width - 2, left));
            int y = Math.max(2, top - 12);
            graphics.fill(x, y, x + width, y + 11, 0xB00C121C);
            graphics.text(font, text, x + 3, y + 2, LABEL_COLOR, false);
        }
    }

    private static void outlineBox(GuiGraphicsExtractor graphics, int left, int top, int right, int bottom, int color) {
        // 1 px outline plus 3 px corner brackets - reads as a hitbox, not a plain rectangle.
        graphics.fill(left, top, right, top + 1, color);
        graphics.fill(left, bottom - 1, right, bottom, color);
        graphics.fill(left, top, left + 1, bottom, color);
        graphics.fill(right - 1, top, right, bottom, color);

        int arm = Math.min(6, Math.max(2, (right - left) / 5));
        int thick = 2;
        fillIf(graphics, left, top, left + arm, top + thick, color);
        fillIf(graphics, left, top, left + thick, top + arm, color);
        fillIf(graphics, right - arm, top, right, top + thick, color);
        fillIf(graphics, right - thick, top, right, top + arm, color);
        fillIf(graphics, left, bottom - thick, left + arm, bottom, color);
        fillIf(graphics, left, bottom - arm, left + thick, bottom, color);
        fillIf(graphics, right - arm, bottom - thick, right, bottom, color);
        fillIf(graphics, right - thick, bottom - arm, right, bottom, color);
    }

    private static void fillIf(GuiGraphicsExtractor graphics, int x1, int y1, int x2, int y2, int color) {
        if (x2 > x1 && y2 > y1) {
            graphics.fill(x1, y1, x2, y2, color);
        }
    }

    private static void drawTracer(GuiGraphicsExtractor graphics, double centerX, double centerY,
                                   double[] screen, int screenX, int screenY) {
        if (screen == null) {
            return;
        }
        double x = screen[0];
        double y = screen[1];
        double dx = x - centerX;
        double dy = y - centerY;
        double length = Math.sqrt(dx * dx + dy * dy);
        if (length < 26.0D) {
            return;
        }
        int steps = (int) Math.min(64, length / 8.0D);
        for (int i = 0; i < steps; i++) {
            if (i % 2 != 0) {
                continue;
            }
            double t = i / (double) steps;
            int px = (int) Math.round(centerX + dx * t);
            int py = (int) Math.round(centerY + dy * t);
            int alpha = 0x30 + (int) (0x50 * t);
            if (px >= 0 && px < screenX - 1 && py >= 0 && py < screenY - 1) {
                graphics.fill(px, py, px + 1, py + 1, (alpha << 24) | (UiTheme.ACCENT & 0xFFFFFF));
            }
        }
    }

    private static void drawPointer(GuiGraphicsExtractor graphics, Font font, double centerX, double centerY,
                                    double[] screen, int screenX, int screenY, String name, double distance) {
        double x;
        double y;
        boolean offscreen = screen == null;
        if (offscreen) {
            // No projection: park the marker on the screen edge nearest the target's compass bearing.
            MobTracker tracker = MobAssist.tracker();
            float yaw = tracker == null ? 0.0F : tracker.aimYaw();
            Minecraft minecraft = Minecraft.getInstance();
            float relative = yaw - (minecraft.player == null ? 0.0F : minecraft.player.getYRot());
            double radians = Math.toRadians(relative - 90.0F);
            x = centerX + Math.cos(radians) * (screenX * 0.34D);
            y = centerY + Math.sin(radians) * (screenY * 0.30D);
        } else {
            x = screen[0];
            y = screen[1] - 14.0D;
        }

        int margin = 22;
        x = Math.max(margin, Math.min(screenX - margin, x));
        y = Math.max(margin, Math.min(screenY - margin, y));

        int cx = (int) Math.round(x);
        int cy = (int) Math.round(y);

        // Small diamond marker with a hollow centre.
        for (int i = 0; i < 5; i++) {
            int half = 5 - i;
            graphics.fill(cx - half, cy - i - 1, cx + half + 1, cy - i, UiTheme.ACCENT);
            graphics.fill(cx - half, cy + i, cx + half + 1, cy + i + 1, UiTheme.ACCENT);
        }
        graphics.fill(cx - 2, cy - 2, cx + 2, cy + 2, UiTheme.PANEL);

        String label = String.format("%s · %.1f m", name, distance);
        int width = font.width(label) + 8;
        int labelX = Math.max(2, Math.min(screenX - width - 2, cx - width / 2));
        int labelY = Math.max(2, Math.min(screenY - 14, cy + 8));
        graphics.fill(labelX, labelY, labelX + width, labelY + 12, 0xC80C121C);
        graphics.text(font, label, labelX + 4, labelY + 2, UiTheme.ACCENT, false);
    }
}
