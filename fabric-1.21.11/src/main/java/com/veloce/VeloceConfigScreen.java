package com.veloce;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.Click;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.screen.narration.NarrationMessageBuilder;
import net.minecraft.client.gui.tooltip.Tooltip;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.client.gui.widget.ClickableWidget;
import net.minecraft.client.gui.widget.SliderWidget;
import net.minecraft.client.input.KeyInput;
import net.minecraft.text.Text;

import java.util.ArrayList;
import java.util.List;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import java.util.function.IntConsumer;
import java.util.function.IntSupplier;

/**
 * Veloce's built-in configuration screen. Used when Cloth Config is not
 * installed, or when the Cloth screen cannot be constructed for any reason.
 * <p>
 * The screen is a compact, adaptive column: a three-way preset selector, two
 * toggles for general behaviour, three rendering/particle toggles, two
 * power-of-two sliders and a Reset/Done footer. Every change is applied to the
 * live config and written to {@code veloce.json}.
 */
public class VeloceConfigScreen extends Screen {

    private static final int MAX_CONTENT_WIDTH = 320;
    private static final int PRESET_HEIGHT = 20;
    private static final int PRESET_GAP = 4;
    private static final int ROWS_TOP_OFFSET = 26; // preset height + 6px gap
    private static final int ROW_HEIGHT = 20;
    private static final int ROW_PITCH = 21;
    private static final int ROW_COUNT = 7;
    private static final int BLOCK_HEIGHT = ROWS_TOP_OFFSET + (ROW_COUNT - 1) * ROW_PITCH + ROW_HEIGHT; // 172
    private static final int FOOTER_HEIGHT = 20;
    private static final int FOOTER_GAP = 8;

    // Palette (ARGB)
    private static final int COLOR_TEXT = 0xFFF1F5F9;
    private static final int COLOR_TEXT_MUTED = 0xFF94A3B8;
    private static final int COLOR_TEXT_DIM = 0xFFCBD5E1;
    private static final int COLOR_ACCENT = 0xFF2DD4BF;
    private static final int COLOR_ACCENT_SOFT = 0xCC2DD4BF;
    private static final int COLOR_ACCENT_DEEP = 0xE614B8A6;
    private static final int COLOR_ACCENT_LINE = 0xFF5EEAD4;
    private static final int COLOR_WARN = 0xFFB45309;
    private static final int COLOR_WARN_DEEP = 0xFF92400E;
    private static final int COLOR_TEXT_ON_ACCENT = 0xFF04211E;
    private static final int COLOR_PANEL = 0xCC161C26;
    private static final int COLOR_PANEL_HOVER = 0xE61D2635;
    private static final int COLOR_BORDER = 0x26FFFFFF;
    private static final int COLOR_PILL_OFF = 0xFF334155;
    private static final int COLOR_TRACK = 0xFF0B1017;
    private static final int COLOR_HANDLE = 0xFFF8FAFC;

    private final Screen parent;
    private final List<PowerOfTwoSlider> sliders = new ArrayList<>();

    private int contentX;
    private int contentWidth;
    private int blockTop;
    private int footerY;

    public VeloceConfigScreen(Screen parent) {
        super(Text.translatable("screen.veloce.config.title"));
        this.parent = parent;
    }

    @Override
    protected void init() {
        VeloceConfig cfg = VeloceConfig.get();
        this.sliders.clear();

        this.contentWidth = Math.min(MAX_CONTENT_WIDTH, Math.max(120, this.width - 24));
        this.contentX = (this.width - this.contentWidth) / 2;
        this.footerY = Math.max(2, this.height - 28);
        int top = 34;
        int available = this.footerY - 4 - top;
        this.blockTop = top + Math.max(0, (available - BLOCK_HEIGHT) / 2);

        // Preset segmented control
        int segWidth = (this.contentWidth - PRESET_GAP * 2) / 3;
        int lastWidth = this.contentWidth - (segWidth + PRESET_GAP) * 2;
        String[] presets = VeloceConfig.PRESETS;
        for (int i = 0; i < presets.length; i++) {
            int segX = this.contentX + i * (segWidth + PRESET_GAP);
            int segW = i == presets.length - 1 ? lastWidth : segWidth;
            this.addDrawableChild(new PresetButton(segX, this.blockTop, segW, PRESET_HEIGHT, presets[i]));
        }

        int rowY = this.blockTop + ROWS_TOP_OFFSET;
        BooleanSupplier pausedWhenDisabled = () -> !VeloceConfig.get().isEnabled();

        // General
        this.addDrawableChild(new ToggleRowWidget(this.contentX, rowY, this.contentWidth, ROW_HEIGHT,
                "option.veloce.enabled", cfg::isEnabled, cfg::setEnabled, false,
                () -> false, "option.veloce.enabled.tooltip"));
        rowY += ROW_PITCH;
        this.addDrawableChild(new ToggleRowWidget(this.contentX, rowY, this.contentWidth, ROW_HEIGHT,
                "option.veloce.debug_hud", cfg::isDebugHudVisible, cfg::setDebugHudVisible, false,
                () -> false, "option.veloce.debug_hud.tooltip"));
        rowY += ROW_PITCH;

        // Rendering
        boolean glBlocked = CompatGuard.blocksGlCache();
        boolean ringBlocked = CompatGuard.blocksPersistentRing();
        this.addDrawableChild(new ToggleRowWidget(this.contentX, rowY, this.contentWidth, ROW_HEIGHT,
                "option.veloce.gl_state_cache", cfg::isGlStateCache, cfg::setGlStateCache, glBlocked,
                pausedWhenDisabled, "option.veloce.gl_state_cache.tooltip"));
        rowY += ROW_PITCH;
        this.addDrawableChild(new ToggleRowWidget(this.contentX, rowY, this.contentWidth, ROW_HEIGHT,
                "option.veloce.ring_buffer", cfg::isPersistentRingBuffer, cfg::setPersistentRingBuffer, ringBlocked,
                pausedWhenDisabled, "option.veloce.ring_buffer.tooltip"));
        rowY += ROW_PITCH;

        // Particles
        this.addDrawableChild(new ToggleRowWidget(this.contentX, rowY, this.contentWidth, ROW_HEIGHT,
                "option.veloce.soa_particles", cfg::isSoaParticleBatch, cfg::setSoaParticleBatch, false,
                pausedWhenDisabled, "option.veloce.soa_particles.tooltip"));
        rowY += ROW_PITCH;

        PowerOfTwoSlider ringSlider = new PowerOfTwoSlider(this.contentX, rowY, this.contentWidth, ROW_HEIGHT,
                "option.veloce.ring_size", "option.veloce.ring_size.value",
                VeloceOptionMath.RING_MIN_EXP, VeloceOptionMath.RING_MAX_EXP,
                cfg.getRingBufferSizeKiB(), cfg::getRingBufferSizeKiB, cfg::setRingBufferSizeKiB,
                ringBlocked, () -> !VeloceConfig.get().isEnabled() || !VeloceConfig.get().isPersistentRingBuffer(),
                "option.veloce.ring_size.tooltip");
        this.addDrawableChild(ringSlider);
        this.sliders.add(ringSlider);
        rowY += ROW_PITCH;

        PowerOfTwoSlider poolSlider = new PowerOfTwoSlider(this.contentX, rowY, this.contentWidth, ROW_HEIGHT,
                "option.veloce.pool_size", "option.veloce.pool_size.value",
                VeloceOptionMath.POOL_MIN_EXP, VeloceOptionMath.POOL_MAX_EXP,
                cfg.getParticlePoolCapacity(), cfg::getParticlePoolCapacity, cfg::setParticlePoolCapacity,
                false, () -> !VeloceConfig.get().isEnabled() || !VeloceConfig.get().isSoaParticleBatch(),
                "option.veloce.pool_size.tooltip");
        this.addDrawableChild(poolSlider);
        this.sliders.add(poolSlider);

        // Footer
        int buttonWidth = (this.contentWidth - FOOTER_GAP) / 2;
        int doneWidth = this.contentWidth - buttonWidth - FOOTER_GAP;
        this.addDrawableChild(ButtonWidget.builder(Text.translatable("screen.veloce.config.reset"), button -> {
                    VeloceConfig.get().resetToDefaults();
                    VeloceRuntime.syncFromConfig();
                    this.refreshSliders();
                })
                .dimensions(this.contentX, this.footerY, buttonWidth, FOOTER_HEIGHT)
                .tooltip(Tooltip.of(Text.translatable("screen.veloce.config.reset.tooltip")))
                .build());
        this.addDrawableChild(ButtonWidget.builder(Text.translatable("option.veloce.done"), button -> this.close())
                .dimensions(this.contentX + buttonWidth + FOOTER_GAP, this.footerY, doneWidth, FOOTER_HEIGHT)
                .build());
    }

    private void refreshSliders() {
        for (PowerOfTwoSlider slider : this.sliders) {
            slider.refreshFromConfig();
        }
    }

    private static String compatSummary() {
        String described = CompatGuard.describe();
        return (described == null || described.isEmpty() || "none".equalsIgnoreCase(described))
                ? Text.translatable("screen.veloce.config.compat.none").getString()
                : described;
    }

    private static Tooltip buildTooltip(String tooltipKey, boolean blocked) {
        Text text = Text.translatable(tooltipKey);
        if (blocked) {
            text = text.copy().append(Text.literal("\n")).append(Text.translatable("option.veloce.on_blocked"));
        }
        return Tooltip.of(text);
    }

    private static void drawBorder(DrawContext context, int x, int y, int width, int height, int color) {
        context.fill(x, y, x + width, y + 1, color);
        context.fill(x, y + height - 1, x + width, y + height, color);
        context.fill(x, y + 1, x + 1, y + height - 1, color);
        context.fill(x + width - 1, y + 1, x + width, y + height - 1, color);
    }

    @Override
    public void render(DrawContext context, int mouseX, int mouseY, float delta) {
        this.renderBackground(context, mouseX, mouseY, delta);

        // Subtle divider under the header.
        int dividerY = Math.max(31, this.blockTop - 5);
        context.fill(this.contentX, dividerY, this.contentX + this.contentWidth, dividerY + 1, COLOR_ACCENT_LINE);

        super.render(context, mouseX, mouseY, delta);

        context.drawCenteredTextWithShadow(this.textRenderer, this.title, this.width / 2, 11, 0xFFFFFFFF);
        context.drawCenteredTextWithShadow(this.textRenderer,
                Text.translatable("screen.veloce.config.compat", compatSummary()),
                this.width / 2, 22, 0xFF8FA3B8);
    }

    @Override
    public void close() {
        VeloceConfig.get().save();
        VeloceRuntime.syncFromConfig();
        MinecraftClient client = this.client != null ? this.client : MinecraftClient.getInstance();
        client.setScreen(this.parent);
    }

    /** One segment of the preset selector. Selecting a preset writes it immediately. */
    private final class PresetButton extends ClickableWidget {

        private final String preset;

        PresetButton(int x, int y, int width, int height, String preset) {
            super(x, y, width, height, VeloceScreens.presetName(preset));
            this.preset = preset;
            this.setTooltip(Tooltip.of(Text.translatable(VeloceScreens.presetKey(preset) + ".tooltip")));
        }

        private boolean selected() {
            return this.preset.equals(VeloceConfig.get().getPreset());
        }

        @Override
        protected void renderWidget(DrawContext context, int mouseX, int mouseY, float delta) {
            int x = this.getX();
            int y = this.getY();
            int w = this.width;
            int h = this.height;
            boolean isSelected = this.selected();
            boolean hot = this.isHovered() || this.isFocused();
            TextRenderer tr = MinecraftClient.getInstance().textRenderer;

            int background;
            int border;
            int textColor;
            if (isSelected) {
                background = COLOR_ACCENT_DEEP;
                border = COLOR_ACCENT_LINE;
                textColor = COLOR_TEXT_ON_ACCENT;
            } else if (hot) {
                background = COLOR_PANEL_HOVER;
                border = COLOR_ACCENT_SOFT;
                textColor = COLOR_TEXT;
            } else {
                background = COLOR_PANEL;
                border = COLOR_BORDER;
                textColor = COLOR_TEXT_DIM;
            }

            context.fill(x, y, x + w, y + h, background);
            drawBorder(context, x, y, w, h, border);

            Text label = this.getMessage();
            int textX = x + (w - tr.getWidth(label)) / 2;
            int textY = y + (h - tr.fontHeight) / 2 + 1;
            if (isSelected) {
                context.drawText(tr, label, textX, textY, textColor, false);
            } else {
                context.drawTextWithShadow(tr, label, textX, textY, textColor);
            }
        }

        @Override
        public void onClick(Click click, boolean doubled) {
            VeloceConfig cfg = VeloceConfig.get();
            if (this.preset.equals(cfg.getPreset())) {
                return;
            }
            cfg.applyPreset(this.preset);
            VeloceRuntime.syncFromConfig();
            VeloceConfigScreen.this.refreshSliders();
        }

        @Override
        protected void appendClickableNarrations(NarrationMessageBuilder builder) {
            this.appendDefaultNarrations(builder);
        }
    }

    /** Compact settings row with a label on the left and a state pill on the right. */
    private final class ToggleRowWidget extends ClickableWidget {

        private final String labelKey;
        private final BooleanSupplier getter;
        private final Consumer<Boolean> setter;
        private final boolean blocked;
        private final BooleanSupplier paused;

        ToggleRowWidget(int x, int y, int width, int height, String labelKey,
                        BooleanSupplier getter, Consumer<Boolean> setter,
                        boolean blocked, BooleanSupplier paused, String tooltipKey) {
            super(x, y, width, height, Text.translatable(labelKey));
            this.labelKey = labelKey;
            this.getter = getter;
            this.setter = setter;
            this.blocked = blocked;
            this.paused = paused;
            this.setTooltip(buildTooltip(tooltipKey, blocked));
        }

        @Override
        protected void renderWidget(DrawContext context, int mouseX, int mouseY, float delta) {
            int x = this.getX();
            int y = this.getY();
            int w = this.width;
            int h = this.height;
            boolean on = this.getter.getAsBoolean();
            boolean isInactive = on && this.blocked;
            boolean isPaused = on && !isInactive && this.paused.getAsBoolean();
            boolean hot = this.isHovered() || this.isFocused();
            TextRenderer tr = MinecraftClient.getInstance().textRenderer;

            context.fill(x, y, x + w, y + h, hot ? COLOR_PANEL_HOVER : COLOR_PANEL);
            drawBorder(context, x, y, w, h, hot ? COLOR_ACCENT_SOFT : COLOR_BORDER);

            int accent = on ? ((isInactive || isPaused) ? 0xFFF59E0B : COLOR_ACCENT) : 0xFF334155;
            context.fill(x, y, x + 3, y + h, accent);

            int labelColor = on ? ((isInactive || isPaused) ? 0xFFE2E8F0 : COLOR_TEXT) : COLOR_TEXT_MUTED;
            context.drawTextWithShadow(tr, Text.translatable(this.labelKey), x + 12, y + (h - tr.fontHeight) / 2 + 1, labelColor);

            Text pillText;
            int pillBackground;
            int pillTextColor;
            if (!on) {
                pillText = Text.translatable("option.veloce.off");
                pillBackground = COLOR_PILL_OFF;
                pillTextColor = 0xFFE2E8F0;
            } else if (isInactive) {
                pillText = Text.translatable("option.veloce.inactive");
                pillBackground = COLOR_WARN;
                pillTextColor = 0xFFFEF3C7;
            } else if (isPaused) {
                pillText = Text.translatable("option.veloce.paused");
                pillBackground = COLOR_WARN_DEEP;
                pillTextColor = 0xFFFDE68A;
            } else {
                pillText = Text.translatable("option.veloce.on");
                pillBackground = COLOR_ACCENT_DEEP;
                pillTextColor = COLOR_TEXT_ON_ACCENT;
            }

            int pillHeight = 14;
            int pillWidth = Math.max(44, tr.getWidth(pillText) + 12);
            int pillX = x + w - 10 - pillWidth;
            int pillY = y + (h - pillHeight) / 2;
            context.fill(pillX, pillY, pillX + pillWidth, pillY + pillHeight, pillBackground);
            int pillTextX = pillX + (pillWidth - tr.getWidth(pillText)) / 2;
            int pillTextY = pillY + (pillHeight - tr.fontHeight) / 2 + 1;
            if (on && !isInactive && !isPaused) {
                context.drawText(tr, pillText, pillTextX, pillTextY, pillTextColor, false);
            } else {
                context.drawTextWithShadow(tr, pillText, pillTextX, pillTextY, pillTextColor);
            }
        }

        @Override
        public void onClick(Click click, boolean doubled) {
            this.setter.accept(!this.getter.getAsBoolean());
            VeloceConfig.get().save();
            VeloceRuntime.syncFromConfig();
        }

        @Override
        protected void appendClickableNarrations(NarrationMessageBuilder builder) {
            this.appendDefaultNarrations(builder);
        }
    }

    /**
     * Slider whose positions are powers of two. The backing value is stored as
     * an exponent between {@code minExp} and {@code maxExp}; mouse dragging
     * snaps to the nearest step, and once focused the left/right arrow keys
     * step one exponent at a time.
     */
    private final class PowerOfTwoSlider extends SliderWidget {

        private final String labelKey;
        private final String valueKey;
        private final int minExp;
        private final int maxExp;
        private final IntSupplier getter;
        private final IntConsumer setter;
        private final boolean inactive;
        private final BooleanSupplier paused;
        private boolean dirty;

        PowerOfTwoSlider(int x, int y, int width, int height, String labelKey, String valueKey,
                         int minExp, int maxExp, int initialValue,
                         IntSupplier getter, IntConsumer setter,
                         boolean inactive, BooleanSupplier paused, String tooltipKey) {
            super(x, y, width, height, Text.empty(),
                    fractionFor(VeloceOptionMath.nearestExponent(initialValue, minExp, maxExp), minExp, maxExp));
            this.labelKey = labelKey;
            this.valueKey = valueKey;
            this.minExp = minExp;
            this.maxExp = maxExp;
            this.getter = getter;
            this.setter = setter;
            this.inactive = inactive;
            this.paused = paused;
            this.updateMessage();
            this.setTooltip(buildTooltip(tooltipKey, inactive));
        }

        private static double fractionFor(int exp, int minExp, int maxExp) {
            if (maxExp <= minExp) {
                return 0.0;
            }
            return (exp - minExp) / (double) (maxExp - minExp);
        }

        private int currentExponent() {
            int span = this.maxExp - this.minExp;
            if (span <= 0) {
                return this.minExp;
            }
            int exp = this.minExp + (int) Math.round(this.value * span);
            return Math.max(this.minExp, Math.min(this.maxExp, exp));
        }

        private Text valueText() {
            int exp = this.currentExponent();
            Text value = Text.translatable(this.valueKey,
                    VeloceOptionMath.formatInt(VeloceOptionMath.valueForExponent(exp)));
            return this.inactive ? Text.translatable("option.veloce.value_inactive", value) : value;
        }

        private void persistIfDirty() {
            if (this.dirty) {
                this.dirty = false;
                VeloceConfig.get().save();
                VeloceRuntime.syncFromConfig();
            }
        }

        void refreshFromConfig() {
            int exp = VeloceOptionMath.nearestExponent(this.getter.getAsInt(), this.minExp, this.maxExp);
            this.dirty = false;
            super.setValue(fractionFor(exp, this.minExp, this.maxExp));
            this.updateMessage();
        }

        @Override
        protected void setValue(double rawValue) {
            double clamped = Math.max(0.0, Math.min(1.0, rawValue));
            int span = this.maxExp - this.minExp;
            int exp = this.minExp + (int) Math.round(clamped * span);
            exp = Math.max(this.minExp, Math.min(this.maxExp, exp));
            super.setValue(fractionFor(exp, this.minExp, this.maxExp));
        }

        @Override
        protected void updateMessage() {
            Text value = this.valueText();
            this.setMessage(Text.translatable(this.labelKey).copy().append(Text.literal(": ")).append(value));
        }

        @Override
        protected void applyValue() {
            int exp = this.currentExponent();
            int newValue = VeloceOptionMath.valueForExponent(exp);
            if (this.getter.getAsInt() != newValue) {
                this.setter.accept(newValue);
                this.dirty = true;
                VeloceRuntime.syncFromConfig();
            }
        }

        @Override
        public boolean keyPressed(KeyInput input) {
            if (input.isEnterOrSpace()) {
                this.sliderFocused = !this.sliderFocused;
                return true;
            }
            if (this.sliderFocused && (input.isLeft() || input.isRight())) {
                int exp = this.currentExponent();
                int next = exp + (input.isRight() ? 1 : -1);
                next = Math.max(this.minExp, Math.min(this.maxExp, next));
                if (next != exp) {
                    super.setValue(fractionFor(next, this.minExp, this.maxExp));
                    this.persistIfDirty();
                    VeloceRuntime.syncFromConfig();
                }
                return true;
            }
            return false;
        }

        @Override
        public void onRelease(Click click) {
            super.onRelease(click);
            this.persistIfDirty();
            VeloceRuntime.syncFromConfig();
        }

        @Override
        public void renderWidget(DrawContext context, int mouseX, int mouseY, float delta) {
            int x = this.getX();
            int y = this.getY();
            int w = this.width;
            int h = this.height;
            boolean hot = this.isHovered() || this.isFocused() || this.sliderFocused;
            boolean dimmed = this.inactive || this.paused.getAsBoolean();
            TextRenderer tr = MinecraftClient.getInstance().textRenderer;

            context.fill(x, y, x + w, y + h, hot ? COLOR_PANEL_HOVER : COLOR_PANEL);
            int border = this.sliderFocused ? 0xFF2DD4BF : (hot ? COLOR_ACCENT_SOFT : COLOR_BORDER);
            drawBorder(context, x, y, w, h, border);

            int accent = dimmed ? COLOR_WARN : COLOR_ACCENT;
            context.fill(x, y, x + 3, y + h, accent);

            int textY = y + (h - tr.fontHeight) / 2 + 1;
            int labelColor = dimmed ? COLOR_TEXT_MUTED : COLOR_TEXT;
            context.drawTextWithShadow(tr, Text.translatable(this.labelKey), x + 12, textY, labelColor);

            Text value = this.valueText();
            int valueColor = dimmed ? COLOR_TEXT_MUTED : COLOR_ACCENT_LINE;
            int valueX = x + w - 10 - tr.getWidth(value);
            context.drawTextWithShadow(tr, value, valueX, textY, valueColor);

            int trackTop = y + h - 4;
            int trackBottom = y + h - 2;
            context.fill(x + 2, trackTop, x + w - 2, trackBottom, COLOR_TRACK);
            int trackWidth = Math.max(0, w - 4);
            int fillWidth = (int) Math.round(trackWidth * this.value);
            if (fillWidth > 0) {
                context.fill(x + 2, trackTop, x + 2 + fillWidth, trackBottom, accent);
            }
            int handleWidth = 4;
            int handleX = x + 2 + Math.max(0, Math.min(trackWidth - handleWidth, fillWidth - handleWidth / 2));
            context.fill(handleX, y + h - 7, handleX + handleWidth, y + h - 1, COLOR_HANDLE);
        }
    }
}
