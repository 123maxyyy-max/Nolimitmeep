package dev.mobassist;

import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.Identifier;

/**
 * Every Fabric rendering registration lives here.
 *
 * <p>26.2 migration notes, verified against Fabric API 0.161.0+26.2:
 * <ul>
 *   <li>the HUD registry moved to {@code ...api.client.rendering.v1.hud.HudElementRegistry}
 *       (it used to live at {@code ...rendering.v1.HudElementRegistry});</li>
 *   <li>{@code ResourceLocation} is now {@link Identifier};</li>
 *   <li>{@code HudElement}'s single method is {@code extractRenderState}, taking a
 *       {@code GuiGraphicsExtractor} and a {@code DeltaTracker} — so the lambda still matches.</li>
 * </ul>
 *
 * <p>One HUD layer draws both the projected overlay (hitboxes, pointer, tracer) and the status card,
 * in that order, so the card always stays on top.</p>
 */
public final class Hooks {

    private static boolean registered;

    private Hooks() {
    }

    public static void registerHud() {
        if (registered) {
            return;
        }
        Identifier id = Identifier.fromNamespaceAndPath(MobAssist.MOD_ID, "overlay");
        HudElementRegistry.addLast(id, (graphics, deltaTracker) -> {
            Minecraft minecraft = Minecraft.getInstance();
            MobOverlay.render(graphics, minecraft);
            MobAssistHud.render(graphics);
        });
        registered = true;
    }
}
