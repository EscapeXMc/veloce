package com.veloce;

import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.text.Text;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Chooses the settings screen implementation at runtime.
 * <p>
 * Cloth Config is an optional dependency: when it is installed (for example
 * through a mod bundle that Jar-in-Jars it) Veloce builds a native Cloth
 * screen; otherwise, or if Cloth fails to construct for any reason, it falls
 * back to Veloce's built-in screen. The Cloth classes are only touched behind
 * the {@link #isClothConfigLoaded()} guard so the mod still loads cleanly when
 * Cloth Config is absent.
 */
public final class VeloceScreens {

    public static final String MOD_CLOTH_CONFIG = "cloth-config";
    public static final String MOD_CLOTH_CONFIG_LEGACY = "cloth-config2";
    public static final String MOD_MODMENU = "modmenu";

    private static final Logger LOG = LoggerFactory.getLogger("veloce");
    private static boolean clothFailureLogged;

    private VeloceScreens() {
    }

    public static boolean isClothConfigLoaded() {
        try {
            FabricLoader loader = FabricLoader.getInstance();
            return loader.isModLoaded(MOD_CLOTH_CONFIG) || loader.isModLoaded(MOD_CLOTH_CONFIG_LEGACY);
        } catch (Throwable t) {
            return false;
        }
    }

    public static boolean isModMenuLoaded() {
        try {
            return FabricLoader.getInstance().isModLoaded(MOD_MODMENU);
        } catch (Throwable t) {
            return false;
        }
    }

    /** Returns a new settings screen parented to {@code parent}. */
    public static Screen openConfig(Screen parent) {
        if (isClothConfigLoaded()) {
            try {
                return VeloceClothConfigScreen.create(parent);
            } catch (Throwable t) {
                if (!clothFailureLogged) {
                    clothFailureLogged = true;
                    LOG.warn("Cloth Config settings screen failed to build; using the built-in Veloce screen instead.", t);
                }
            }
        }
        return new VeloceConfigScreen(parent);
    }

    /** Translation key for a stored preset constant. */
    public static String presetKey(String preset) {
        if (VeloceConfig.PRESET_LOW_SPEC_8GB.equals(preset)) {
            return "option.veloce.preset.low_spec_8gb";
        }
        if (VeloceConfig.PRESET_COMPETITIVE.equals(preset)) {
            return "option.veloce.preset.competitive";
        }
        return "option.veloce.preset.balanced";
    }

    public static Text presetName(String preset) {
        return Text.translatable(presetKey(preset));
    }

    public static Text uiBackendName() {
        return Text.translatable(isClothConfigLoaded() ? "ui.veloce.cloth_config" : "ui.veloce.builtin");
    }
}
