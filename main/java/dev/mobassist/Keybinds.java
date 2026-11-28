package dev.mobassist;

import com.mojang.blaze3d.platform.InputConstants;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.minecraft.client.KeyMapping;
import net.minecraft.resources.Identifier;

/**
 * Single adapter for Fabric's 26.2 key-mapping API.
 *
 * <p>26.2 changed keybind registration in three ways, all handled here:
 * <ul>
 *   <li>the API moved from {@code ...client.keybinding.v1.KeyBindingHelper} to
 *       {@code ...client.keymapping.v1.KeyMappingHelper};</li>
 *   <li>{@code KeyMapping} no longer takes a category <em>string</em> — it takes a registered
 *       {@link KeyMapping.Category} object, created with {@code KeyMapping.Category.register(...)};</li>
 *   <li>the key code is wrapped in an {@link InputConstants.Type} ({@code KEYSYM} for keyboard,
 *       {@code MOUSE} for mouse buttons).</li>
 * </ul>
 *
 * <p>This class is named {@code Keybinds} rather than {@code KeyMappingHelper} on purpose: Fabric's own
 * helper is called {@code KeyMappingHelper}, and a single-type import of a class with the same simple
 * name as the declaring class is a compile error in Java.</p>
 */
public final class Keybinds {

    /** Registered once, before {@code Minecraft.options} exists. */
    private static KeyMapping.Category category;

    private Keybinds() {
    }

    /**
     * Creates (once) and returns the controls-menu category for this mod.
     *
     * <p>Must be called during client init — Fabric throws if a key mapping is registered after
     * {@code Minecraft.options} has been initialised.</p>
     */
    public static KeyMapping.Category category() {
        if (category == null) {
            category = KeyMapping.Category.register(
                    Identifier.fromNamespaceAndPath(MobAssist.MOD_ID, "controls"));
        }
        return category;
    }

    /** Registers a keyboard bind with the mod's own category so it is rebindable in Controls. */
    public static KeyMapping register(String translationKey, int defaultKeyCode) {
        return KeyMappingHelper.registerKeyMapping(new KeyMapping(
                translationKey,
                InputConstants.Type.KEYSYM,
                defaultKeyCode,
                category()));
    }
}
