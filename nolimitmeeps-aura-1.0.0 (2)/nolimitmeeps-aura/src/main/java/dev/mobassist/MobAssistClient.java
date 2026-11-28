package dev.mobassist;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import org.lwjgl.glfw.GLFW;

/**
 * Client entry point: wires the tick loop, the two keybinds and the HUD hook.
 *
 * <p>26.2 migration:
 * <ul>
 *   <li>screens are opened and closed through {@code minecraft.gui.setScreen(...)} — the
 *       {@code Minecraft.setScreen} shortcut is gone;</li>
 *   <li>keybinds come from {@link Keybinds}, which uses the renamed
 *       {@code client.keymapping.v1.KeyMappingHelper} and a registered
 *       {@code KeyMapping.Category}.</li>
 * </ul>
 *
 * <p>The previous "is a screen already open?" guards were removed on purpose: key mappings are not
 * polled by vanilla while a screen has focus, so {@code consumeClick()} cannot fire there. Dropping
 * the guard removes a dependency on the internal current-screen field.</p>
 *
 * <p>NoLimitMeeps Aura uses no mixins, so it cannot clash with other client mods that patch the same
 * Minecraft classes — everything runs through Fabric API events, vanilla key mappings and the
 * vanilla HUD callback.</p>
 */
public final class MobAssistClient implements ClientModInitializer {

    public static final String KEY_CATEGORY = "key.categories.nolimitmeepsaura";
    public static final String KEY_OPEN = "key.nolimitmeepsaura.open";
    public static final String KEY_TOGGLE = "key.nolimitmeepsaura.toggle";

    private static KeyMapping openKey;
    private static KeyMapping toggleKey;

    private MobAssistConfig config;
    private MobTracker tracker;
    private SafetySystem safety;
    private MovementController movement;

    @Override
    public void onInitializeClient() {
        config = MobAssistConfig.get();

        tracker = new MobTracker(config);
        safety = new SafetySystem(config);
        movement = new MovementController(config, safety);

        MobAssist.setTracker(tracker);
        MobAssist.setSafety(safety);
        MobAssist.setMovement(movement);

        // The category must be registered before Minecraft.options is initialised.
        Keybinds.category();
        openKey = Keybinds.register(KEY_OPEN, GLFW.GLFW_KEY_I);
        toggleKey = Keybinds.register(KEY_TOGGLE, GLFW.GLFW_KEY_K);

        ClientTickEvents.END_CLIENT_TICK.register(this::onEndTick);
        Hooks.registerHud();

        MobAssist.LOGGER.info("NoLimitMeeps Aura ready - I opens settings, K toggles the mod");
    }

    private void onEndTick(Minecraft client) {
        if (client.player == null || client.level == null) {
            tracker.clear();
            movement.releaseAll(client);
            MobAssist.setLastReason(SafetySystem.Reason.DISABLED);
            return;
        }

        // consumeClick() drains queued presses, so holding a key never re-triggers.
        while (openKey.consumeClick()) {
            client.gui.setScreen(new MobAssistScreen(config, tracker));
        }
        while (toggleKey.consumeClick()) {
            config.toggleEnabled();
            if (!config.detectionActive()) {
                tracker.clearTarget();
                movement.releaseAll(client);
            }
        }

        tracker.tick(client);
        movement.tick(client, tracker);
        MobAssist.setLastReason(movement.lastReason());
    }

    public static KeyMapping openKey() {
        return openKey;
    }

    public static KeyMapping toggleKey() {
        return toggleKey;
    }
}
