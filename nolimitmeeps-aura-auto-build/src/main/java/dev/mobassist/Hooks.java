package dev.mobassist;

import net.fabricmc.fabric.api.client.rendering.v1.HudElementRegistry;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.ResourceLocation;

/**
 * Every Fabric rendering registration lives here.
 *
 * <p>One HUD layer draws both the projected overlay (hitboxes, pointer, tracer) and the status card,
 * in that order, so the card always stays on top. Should a future Fabric API revision move these
 * entry points, this is the only file that needs touching.</p>
 */
public final class Hooks {

    private static boolean registered;

    private Hooks() {
    }

    public static void registerHud() {
        if (registered) {
            return;
        }
        ResourceLocation id = ResourceLocation.fromNamespaceAndPath(MobAssist.MOD_ID, "overlay");
        HudElementRegistry.addLast(id, (graphics, tickCounter) -> {
            Minecraft minecraft = Minecraft.getInstance();
            MobOverlay.render(graphics, minecraft, 0.0F);
            MobAssistHud.render(graphics, 0.0F);
        });
        registered = true;
    }
}
