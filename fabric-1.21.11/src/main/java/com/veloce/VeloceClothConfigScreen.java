package com.veloce;

import me.shedaniel.clothconfig2.api.ConfigBuilder;
import me.shedaniel.clothconfig2.api.ConfigCategory;
import me.shedaniel.clothconfig2.api.ConfigEntryBuilder;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.text.Text;

/**
 * Cloth Config API implementation of Veloce's settings screen.
 * <p>
 * This class is only loaded after {@link VeloceScreens#isClothConfigLoaded()}
 * succeeds, so Cloth Config stays an optional dependency. Cloth's config
 * entries buffer edits until "Save Changes" is pressed; the saving runnable
 * overlays the user's explicit edits on top of any preset change and then
 * writes {@code veloce.json} and resynchronises the runtime.
 */
public final class VeloceClothConfigScreen {

    private VeloceClothConfigScreen() {
    }

    public static Screen create(Screen parent) {
        VeloceConfig cfg = VeloceConfig.get();
        Draft initial = Draft.from(cfg);
        Draft draft = initial.copy();

        ConfigBuilder builder = ConfigBuilder.create()
                .setParentScreen(parent)
                .setTitle(Text.translatable("screen.veloce.config.title"))
                .setDoesConfirmSave(false)
                .setSavingRunnable(() -> applyDraft(draft, initial));

        ConfigEntryBuilder entry = builder.entryBuilder();

        // ------------------------------------------------------------------
        // General
        // ------------------------------------------------------------------
        ConfigCategory general = builder.getOrCreateCategory(Text.translatable("category.veloce.general"));
        general.setDescription(new Text[]{Text.translatable("category.veloce.general.description")});
        general.addEntry(entry.startTextDescription(Text.translatable("screen.veloce.config.subtitle"))
                .setColor(0x94A3B8)
                .build());
        general.addEntry(entry.startSelector(Text.translatable("option.veloce.preset"),
                        VeloceConfig.PRESETS, initial.preset)
                .setDefaultValue(VeloceConfig.PRESET_BALANCED)
                .setNameProvider(VeloceScreens::presetName)
                .setTooltip(Text.translatable("option.veloce.preset.tooltip"))
                .setSaveConsumer(value -> {
                    if (value != null) {
                        draft.preset = value;
                    }
                })
                .build());
        general.addEntry(entry.startBooleanToggle(Text.translatable("option.veloce.enabled"), initial.enabled)
                .setDefaultValue(true)
                .setTooltip(Text.translatable("option.veloce.enabled.tooltip"))
                .setSaveConsumer(value -> draft.enabled = Boolean.TRUE.equals(value))
                .build());
        general.addEntry(entry.startBooleanToggle(Text.translatable("option.veloce.debug_hud"), initial.debugHud)
                .setDefaultValue(false)
                .setTooltip(Text.translatable("option.veloce.debug_hud.tooltip"))
                .setSaveConsumer(value -> draft.debugHud = Boolean.TRUE.equals(value))
                .build());

        // ------------------------------------------------------------------
        // Rendering
        // ------------------------------------------------------------------
        boolean glBlocked = CompatGuard.blocksGlCache();
        boolean ringBlocked = CompatGuard.blocksPersistentRing();

        ConfigCategory rendering = builder.getOrCreateCategory(Text.translatable("category.veloce.rendering"));
        rendering.setDescription(new Text[]{Text.translatable("category.veloce.rendering.description")});
        rendering.addEntry(entry.startBooleanToggle(Text.translatable("option.veloce.gl_state_cache"), initial.glStateCache)
                .setDefaultValue(true)
                .setTooltip(Text.translatable(glBlocked
                        ? "option.veloce.gl_state_cache.tooltip.blocked"
                        : "option.veloce.gl_state_cache.tooltip"))
                .setSaveConsumer(value -> draft.glStateCache = Boolean.TRUE.equals(value))
                .build());
        rendering.addEntry(entry.startBooleanToggle(Text.translatable("option.veloce.ring_buffer"), initial.persistentRingBuffer)
                .setDefaultValue(true)
                .setTooltip(Text.translatable(ringBlocked
                        ? "option.veloce.ring_buffer.tooltip.blocked"
                        : "option.veloce.ring_buffer.tooltip"))
                .setSaveConsumer(value -> draft.persistentRingBuffer = Boolean.TRUE.equals(value))
                .build());
        rendering.addEntry(entry.startIntSlider(Text.translatable("option.veloce.ring_size"),
                        initial.ringExp,
                        VeloceOptionMath.RING_MIN_EXP,
                        VeloceOptionMath.RING_MAX_EXP)
                .setDefaultValue(VeloceOptionMath.RING_DEFAULT_EXP)
                .setTextGetter(exp -> ringSizeText(exp, ringBlocked))
                .setTooltip(Text.translatable("option.veloce.ring_size.tooltip"))
                .setSaveConsumer(exp -> {
                    if (exp != null) {
                        draft.ringExp = exp;
                    }
                })
                .build());

        // ------------------------------------------------------------------
        // Particles
        // ------------------------------------------------------------------
        ConfigCategory particles = builder.getOrCreateCategory(Text.translatable("category.veloce.particles"));
        particles.setDescription(new Text[]{Text.translatable("category.veloce.particles.description")});
        particles.addEntry(entry.startBooleanToggle(Text.translatable("option.veloce.soa_particles"), initial.soaParticleBatch)
                .setDefaultValue(true)
                .setTooltip(Text.translatable("option.veloce.soa_particles.tooltip"))
                .setSaveConsumer(value -> draft.soaParticleBatch = Boolean.TRUE.equals(value))
                .build());
        particles.addEntry(entry.startIntSlider(Text.translatable("option.veloce.pool_size"),
                        initial.poolExp,
                        VeloceOptionMath.POOL_MIN_EXP,
                        VeloceOptionMath.POOL_MAX_EXP)
                .setDefaultValue(VeloceOptionMath.POOL_DEFAULT_EXP)
                .setTextGetter(VeloceClothConfigScreen::poolSizeText)
                .setTooltip(Text.translatable("option.veloce.pool_size.tooltip"))
                .setSaveConsumer(exp -> {
                    if (exp != null) {
                        draft.poolExp = exp;
                    }
                })
                .build());

        // ------------------------------------------------------------------
        // About
        // ------------------------------------------------------------------
        ConfigCategory about = builder.getOrCreateCategory(Text.translatable("category.veloce.about"));
        about.addEntry(entry.startTextDescription(Text.translatable("about.veloce.description"))
                .setColor(0xE2E8F0)
                .build());
        about.addEntry(entry.startTextDescription(Text.translatable("about.veloce.version", VersionInfo.MOD_VERSION))
                .setColor(0x94A3B8)
                .build());
        about.addEntry(entry.startTextDescription(Text.translatable("about.veloce.authors", VersionInfo.MOD_AUTHOR))
                .setColor(0x94A3B8)
                .build());
        about.addEntry(entry.startTextDescription(Text.translatable("about.veloce.ui_backend",
                        Text.translatable("ui.veloce.cloth_config")))
                .setColor(0x2DD4BF)
                .build());
        about.addEntry(entry.startTextDescription(Text.translatable("about.veloce.keys"))
                .setColor(0x94A3B8)
                .build());
        about.addEntry(entry.startTextDescription(Text.translatable("about.veloce.compat", compatSummary()))
                .setColor(0x94A3B8)
                .build());
        about.addEntry(entry.startTextDescription(Text.translatable("about.veloce.config_file", configPath()))
                .setColor(0x94A3B8)
                .build());

        return builder.build();
    }

    private static Text ringSizeText(int exp, boolean blocked) {
        Text base = Text.translatable("option.veloce.ring_size.value",
                VeloceOptionMath.formatInt(VeloceOptionMath.valueForExponent(exp)));
        return blocked ? Text.translatable("option.veloce.value_inactive", base) : base;
    }

    private static Text poolSizeText(int exp) {
        return Text.translatable("option.veloce.pool_size.value",
                VeloceOptionMath.formatInt(VeloceOptionMath.valueForExponent(exp)));
    }

    private static String compatSummary() {
        String described = CompatGuard.describe();
        return (described == null || described.isEmpty() || "none".equalsIgnoreCase(described))
                ? Text.translatable("screen.veloce.config.compat.none").getString()
                : described;
    }

    private static String configPath() {
        Object file = VeloceConfig.getConfigFile();
        return file == null ? Text.translatable("about.veloce.config_file.uninitialized").getString() : String.valueOf(file);
    }

    private static void applyDraft(Draft draft, Draft initial) {
        VeloceConfig live = VeloceConfig.get();

        // Apply a preset first so its values become the baseline; explicit edits
        // the user made in the other widgets are then overlaid on top.
        if (!draft.preset.equals(initial.preset)) {
            live.applyPreset(draft.preset);
        }
        if (draft.enabled != initial.enabled) {
            live.setEnabled(draft.enabled);
        }
        if (draft.debugHud != initial.debugHud) {
            live.setDebugHudVisible(draft.debugHud);
        }
        if (draft.glStateCache != initial.glStateCache) {
            live.setGlStateCache(draft.glStateCache);
        }
        if (draft.persistentRingBuffer != initial.persistentRingBuffer) {
            live.setPersistentRingBuffer(draft.persistentRingBuffer);
        }
        if (draft.soaParticleBatch != initial.soaParticleBatch) {
            live.setSoaParticleBatch(draft.soaParticleBatch);
        }
        if (draft.ringExp != initial.ringExp) {
            live.setRingBufferSizeKiB(VeloceOptionMath.valueForExponent(draft.ringExp));
        }
        if (draft.poolExp != initial.poolExp) {
            live.setParticlePoolCapacity(VeloceOptionMath.valueForExponent(draft.poolExp));
        }

        live.save();
        VeloceRuntime.syncFromConfig();
    }

    /** Editable copy of every Veloce option, used to diff user edits against the opening state. */
    private static final class Draft {
        String preset;
        boolean enabled;
        boolean debugHud;
        boolean glStateCache;
        boolean persistentRingBuffer;
        boolean soaParticleBatch;
        int ringExp;
        int poolExp;

        static Draft from(VeloceConfig cfg) {
            Draft draft = new Draft();
            draft.preset = cfg.getPreset();
            draft.enabled = cfg.isEnabled();
            draft.debugHud = cfg.isDebugHudVisible();
            draft.glStateCache = cfg.isGlStateCache();
            draft.persistentRingBuffer = cfg.isPersistentRingBuffer();
            draft.soaParticleBatch = cfg.isSoaParticleBatch();
            draft.ringExp = VeloceOptionMath.nearestExponent(cfg.getRingBufferSizeKiB(),
                    VeloceOptionMath.RING_MIN_EXP, VeloceOptionMath.RING_MAX_EXP);
            draft.poolExp = VeloceOptionMath.nearestExponent(cfg.getParticlePoolCapacity(),
                    VeloceOptionMath.POOL_MIN_EXP, VeloceOptionMath.POOL_MAX_EXP);
            return draft;
        }

        Draft copy() {
            Draft copy = new Draft();
            copy.preset = preset;
            copy.enabled = enabled;
            copy.debugHud = debugHud;
            copy.glStateCache = glStateCache;
            copy.persistentRingBuffer = persistentRingBuffer;
            copy.soaParticleBatch = soaParticleBatch;
            copy.ringExp = ringExp;
            copy.poolExp = poolExp;
            return copy;
        }
    }
}
