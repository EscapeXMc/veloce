package com.veloce;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawContext;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Veloce debug HUD overlay: frame pacing, GL state cache savings, persistent
 * staging ring status, particle batching counters and detected compatible mods.
 * Rendered at most once per frame from the in-game HUD or any open screen.
 */
public final class DebugHudOverlay {

    private static final int BACKGROUND_COLOR = 0x90000000;
    private static final int HEADER_COLOR = 0xFFFFD700;
    private static final int TEXT_COLOR = 0xFFFFFFFF;
    private static final int DIM_COLOR = 0xFFB0B0B0;

    private DebugHudOverlay() {
    }

    /** Called from the HUD / screen mixins every frame. */
    public static void render(DrawContext context) {
        if (!VeloceRuntime.shouldRenderDebugHud() || !VeloceRuntime.markHudRendered()) {
            return;
        }
        MinecraftClient client = MinecraftClient.getInstance();
        if (client == null || client.textRenderer == null) {
            return;
        }
        TextRenderer textRenderer = client.textRenderer;

        List<String> lines = new ArrayList<>(8);
        List<Integer> colors = new ArrayList<>(8);

        add(lines, colors, "Veloce " + VersionInfo.MOD_VERSION + " - Fabric 1.21.11", HEADER_COLOR);

        if (VeloceRuntime.getLastFrameMs() > 0.0) {
            add(lines, colors, String.format(Locale.ROOT,
                    "FPS: %.1f | avg %.2f ms | last %.2f ms",
                    VeloceRuntime.getFps(),
                    VeloceRuntime.getAverageFrameMs(),
                    VeloceRuntime.getLastFrameMs()), TEXT_COLOR);
            add(lines, colors, String.format(Locale.ROOT,
                    "1%% low: %.1f FPS (%.2f ms)",
                    VeloceRuntime.getOnePercentLowFps(),
                    VeloceRuntime.getOnePercentLowMs()), TEXT_COLOR);
        } else {
            add(lines, colors, "FPS: collecting frame samples...", DIM_COLOR);
        }

        add(lines, colors, describeGlCache(), TEXT_COLOR);
        add(lines, colors, "Staging: " + VeloceRuntime.describeStaging(), TEXT_COLOR);
        add(lines, colors, String.format(Locale.ROOT,
                "Particles: SoA %s | spawned %d | SoA ticked %d | vanilla ticked %d",
                VeloceRuntime.isSoaActive() ? "ON" : "OFF",
                VeloceRuntime.getParticlesSpawned(),
                VeloceRuntime.getParticlesSoaTicked(),
                VeloceRuntime.getParticlesVanillaTicked()), TEXT_COLOR);
        add(lines, colors, "Compat mods: " + CompatGuard.describe(), DIM_COLOR);

        int width = 0;
        for (String line : lines) {
            int lineWidth = textRenderer.getWidth(line);
            if (lineWidth > width) {
                width = lineWidth;
            }
        }

        int left = 2;
        int top = 2;
        int right = left + width + 8;
        int bottom = top + lines.size() * 10 + 6;
        context.fill(left, top, right, bottom, BACKGROUND_COLOR);

        int textX = left + 4;
        int textY = top + 4;
        for (int i = 0; i < lines.size(); i++) {
            context.drawTextWithShadow(textRenderer, lines.get(i), textX, textY + i * 10, colors.get(i));
        }
    }

    private static String describeGlCache() {
        if (VeloceRuntime.isGlCacheActive()) {
            return String.format(Locale.ROOT,
                    "GL cache: %d/%d binds deduped last frame (%.1f%%) | total saved %d",
                    GlStateCache.getLastFrameSaved(),
                    GlStateCache.getLastFrameTotal(),
                    GlStateCache.getLastFrameSavedPercent(),
                    GlStateCache.getTotalSaved());
        }
        if (CompatGuard.blocksGlCache()) {
            return "GL cache: inactive (Sodium/VulkanMod owns the GL backend)";
        }
        return "GL cache: off";
    }

    private static void add(List<String> lines, List<Integer> colors, String text, int color) {
        lines.add(text);
        colors.add(color);
    }
}
