# Veloce

**Less stuttering, more frames—without touching how the game looks.**

A client-side Fabric performance mod that trims render-thread overhead and particle churn, with zero visual changes.

---

![With & Without difference](https://cdn.modrinth.com/data/cached_images/e4e3534f531ab9b4f8d524c9021c15a32157ecfc.png)

---

## Overview

**Veloce**  is a lightweight, 100% client-side performance mod for Minecraft **Fabric 1.21.11**. It focuses on frame pacing and stutter reduction rather than altering vanilla rendering or visuals.

## How It Works

* **GL State Cache** — Deduplicates consecutive redundant buffer and vertex-array binds before they hit the driver.
* **Persistent Staging Ring Buffer** — Uses persistently mapped buffer storage with fence-based wrap sync on OpenGL 4.4+, with a safe fallback for older drivers.
* **SoA Particle Pool** — Ticks eligible base particles through structure-of-arrays (SoA) storage while keeping custom particles on the vanilla path.

## Features & Controls

* **Presets:** `LOW_SPEC_8GB`, `BALANCED`, and `COMPETITIVE`
* **Configuration:** Built-in settings screen with **ModMenu** compatibility
* **Debug HUD:** Toggleable overlay displaying FPS, 1% lows, frame times, cache savings, and particle stats

## Compatibility

* **Auto-Detection & Guardrails:** Detects **Sodium**, **Iris**, **Lithium**, **FerriteCore**, **ImmediatelyFast**, and **VulkanMod**, automatically disabling conflicting hooks when Sodium or VulkanMod owns the OpenGL backend.
* **Requirements:** Fabric API
* **Side:** Client-side only (safe for multiplayer)
* **Target Version:** Fabric `1.21.11`
