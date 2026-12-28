# Veloce

**Less stuttering, more frames—without touching how the game looks.**

Veloce is a 100% client-side Minecraft performance mod. The current milestone ships a
compiling **Fabric 1.21.11** mod built from shared, loader-free optimization primitives.

## Current milestone: Fabric 1.21.11

| Component | Status |
|-----------|--------|
| `:common` (loader-free Java 8 primitives) | Implemented |
| `:fabric-1.21.11` (Fabric + ModMenu) | Implemented, builds a remapped `.jar` |
| Quilt / Forge / NeoForge | Not yet — planned |
| Multi-version matrix (1.16.5 – 26.x) | Not yet — planned |

> Note: Quilt, Forge, NeoForge and the multi-version Stonecutter matrix are future
> milestones and are not part of this build. The repository currently contains only
> `:common` and `:fabric-1.21.11`.

## What it does

All optimization switches live in `config/veloce.json` and can be changed in-game
(**F7** by default) or through ModMenu. Presets: `LOW_SPEC_8GB`, `BALANCED`,
`COMPETITIVE`.

Veloce ships two settings UIs:

- **Cloth Config API** (optional) — when Cloth Config is installed (directly or via
  Jar-in-Jar), Veloce builds a native multi-category Cloth screen (General, Rendering,
  Particles, About) with presets, toggles, logarithmic power-of-two sliders and About
  info. Cloth is a compile-only dependency and is never bundled by Veloce.
- **Built-in screen** — used automatically when Cloth Config is absent (or fails to
  construct). It is a compact, adaptive panel with a segmented preset selector,
  labelled toggle rows with ON / OFF / PAUSED / INACTIVE states, power-of-two sliders
  with keyboard stepping, tooltips and a Reset / Done footer.

- **GL state cache** (`common/GlStateCache`) — deduplicates consecutive identical
  `GL_ARRAY_BUFFER` and vertex-array binds before they reach the driver. Disabled
  automatically when Sodium or VulkanMod is installed, because those mods own the GL
  backend.
- **Persistent staging ring buffer** (`common/PersistentRingBuffer`) — OpenGL 4.4+
  persistent mapped `GL_ARRAY_BUFFER` ring (`glBufferStorage` + fence-based wrap
  synchronisation) used to stage `_glBufferSubData` uploads. Every `glBufferStorage` /
  `GL_MAP_PERSISTENT_BIT` use is guarded by `GL.getCapabilities().OpenGL44`; below
  that it stays inactive and uploads use the vanilla path. Disabled under Sodium /
  VulkanMod.
- **SoA particle pool** (`common/SoaParticlePool`) — batches base `Particle` ticking
  through structure-of-arrays storage. Particles that override `tick()` or `move()`
  stay on the exact vanilla `tickParticle` path.
- **Debug HUD** (F6 by default) — FPS, average / last frame time, 1% low, GL cache
  savings, staging ring status, particle counters and detected compatible mods.
- **Compat guard** — detects `sodium`, `iris`, `lithium`, `ferritecore`,
  `immediatelyfast` and `vulkanmod` without hard dependencies.

### 100% client-side

- `common/` is plain Java with only `compileOnly` dependencies (`gson`, `slf4j-api`,
  `lwjgl-opengl`); it contains no Fabric or Minecraft classes and is bundled into the
  mod jar.
- The Fabric entry point is `ClientModInitializer`; `fabric.mod.json` declares
  `"environment": "client"`.
- Config JSON uses Minecraft's bundled Gson — no `org.json` and no Jar-in-Jar.

## Project layout

```
veloce/
├─ settings.gradle            # includes :common and :fabric-1.21.11
├─ build.gradle
├─ gradle.properties
├─ gradlew / gradlew.bat
├─ common/
│  ├─ build.gradle            # Java 8 target, compileOnly deps
│  └─ src/main/java/com/veloce/
│     ├─ VersionInfo.java
│     ├─ VeloceConfig.java
│     ├─ GlStateCache.java
│     ├─ PersistentRingBuffer.java
│     └─ SoaParticlePool.java
└─ fabric-1.21.11/
   ├─ build.gradle            # Fabric Loom 1.13.6, Yarn 1.21.11+build.6
   └─ src/main/
      ├─ java/com/veloce/
      │  ├─ VeloceMod.java          # ClientModInitializer, key bindings, events
      │  ├─ VeloceModMenu.java      # ModMenuApi integration
      │  ├─ VeloceScreens.java      # Cloth Config / built-in screen router
      │  ├─ VeloceClothConfigScreen.java # Optional Cloth Config screen
      │  ├─ VeloceOptionMath.java   # Power-of-two slider math
      │  ├─ VeloceConfigScreen.java # Built-in settings screen
      │  ├─ DebugHudOverlay.java    # HUD renderer
      │  ├─ VeloceRuntime.java      # Render-thread wiring of common primitives
      │  ├─ CompatGuard.java
      │  └─ mixin/                  # 7 mixins + 2 accessors
      └─ resources/
         ├─ fabric.mod.json
         ├─ veloce.mixins.json
         └─ assets/veloce/lang/en_us.json
```

## Building

Requires JDK 21. The Gradle wrapper downloads Gradle 8.14.8 on first use.

```bash
./gradlew :fabric-1.21.11:build
```

Output: `fabric-1.21.11/build/libs/veloce-fabric-1.21.11-1.0.0.jar`

## Key bindings

| Key | Action |
|-----|--------|
| F6  | Toggle Veloce debug HUD |
| F7  | Open Veloce settings |

Both can be rebound under Controls → Veloce.
