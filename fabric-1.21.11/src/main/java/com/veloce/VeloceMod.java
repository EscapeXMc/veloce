package com.veloce;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLifecycleEvents;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.client.util.InputUtil;
import net.minecraft.util.Identifier;
import org.lwjgl.glfw.GLFW;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Veloce - Fabric 1.21.11 client-side performance mod.
 * Implements {@link ClientModInitializer} so nothing is ever loaded on a
 * dedicated server.
 */
public class VeloceMod implements ClientModInitializer {

    public static final Logger LOG = LoggerFactory.getLogger("veloce");

    private static KeyBinding toggleDebugHudKey;
    private static KeyBinding openConfigKey;

    @Override
    public void onInitializeClient() {
        CompatGuard.init();
        VeloceConfig.init(FabricLoader.getInstance().getConfigDir());
        VeloceRuntime.syncFromConfig();

        KeyBinding.Category category = KeyBinding.Category.create(Identifier.of(VersionInfo.MOD_ID, "main"));
        toggleDebugHudKey = KeyBindingHelper.registerKeyBinding(new KeyBinding(
                "key.veloce.toggle_debug",
                InputUtil.Type.KEYSYM,
                GLFW.GLFW_KEY_F6,
                category));
        openConfigKey = KeyBindingHelper.registerKeyBinding(new KeyBinding(
                "key.veloce.open_config",
                InputUtil.Type.KEYSYM,
                GLFW.GLFW_KEY_F7,
                category));

        ClientTickEvents.END_CLIENT_TICK.register(this::onEndClientTick);
        ClientLifecycleEvents.CLIENT_STOPPING.register(client -> VeloceRuntime.shutdown());

        LOG.info("Veloce {} initialized (Fabric 1.21.11, client-only). Config: {}. Compat mods: {}",
                VersionInfo.MOD_VERSION,
                VeloceConfig.getConfigFile(),
                CompatGuard.describe());
    }

    private void onEndClientTick(MinecraftClient client) {
        while (toggleDebugHudKey.wasPressed()) {
            VeloceConfig cfg = VeloceConfig.get();
            cfg.setDebugHudVisible(!cfg.isDebugHudVisible());
            cfg.save();
            VeloceRuntime.syncFromConfig();
        }
        while (openConfigKey.wasPressed()) {
            client.setScreen(VeloceScreens.openConfig(client.currentScreen));
        }
    }
}
