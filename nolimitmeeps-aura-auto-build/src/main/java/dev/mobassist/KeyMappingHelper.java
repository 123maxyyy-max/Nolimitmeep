package dev.mobassist;

import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.minecraft.client.KeyMapping;

/**
 * Single adapter for the Fabric keybinding API.
 *
 * <p>Binds are registered in the vanilla Controls screen under their own category, so both can be
 * rebound by the player and never shadow a vanilla action. If a future Minecraft version changes the
 * {@link KeyMapping} constructor (for example to registered category objects), this is the only
 * place that needs updating.</p>
 */
public final class KeyMappingHelper {

    private KeyMappingHelper() {
    }

    public static KeyMapping register(String translationKey, int defaultKeyCode) {
        KeyMapping mapping = new KeyMapping(translationKey, defaultKeyCode, MobAssistClient.KEY_CATEGORY);
        return KeyBindingHelper.registerKeyBinding(mapping);
    }
}
