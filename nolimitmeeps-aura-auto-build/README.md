# NoLimitMeeps Aura

A client-side Minecraft **Fabric** mod for **Minecraft 26.2**: hostile-mob detection,
real hitbox visualisation, a custom settings GUI, human-like movement for single-player
worlds, and a survival system that will refuse to walk you into water, lava or off a cliff.

`environment: client` — it can be installed on a client that joins vanilla servers, but
automated movement disables itself outside single-player (see *Safety*).

---

## 1. Features

| Area | What it does |
| --- | --- |
| Detection | Finds hostile mobs within a configurable radius using the game's own `Enemy` interface / `MobCategory.MONSTER`. **No name lists**, so modded mobs work. Players are excluded before the type is even inspected. |
| Hitboxes | Uses `entity.getBoundingBox()` and filters on the real Y extent (`maxY - minY`), not the model. Default minimum height **1.3 blocks**, adjustable in the GUI. |
| Tracking | Nearest eligible mob with a switch margin and a 20-tick grace window, so the readout does not flicker between two mobs. Distance and aim are eased, never snapped. |
| GUI | Custom-drawn (`I`) panel: dark surfaces, single mint accent, rounded cards, animated switches, draggable sliders, Done button. Every control reads *and* writes the config. |
| HUD | Compact card (toggleable, scalable, offset) + projected hitbox boxes, dashed tracer and an off-screen pointer. |
| Movement | Eased yaw/pitch with per-tick clamp, slow sine wobble plus a per-session random phase, random micro-pauses, sprint only at range. Single-player only. |
| Survival | Real block/fluid sampling for water, lava, cliffs, cactus/berry/powder-snow/cobweb, with detour probing before every forward step. |
| Config | `config/nolimitmeepsaura.json`, atomic write, per-field fallback, clamping, corruption-safe, one-time migration from `mobassist.json`. |

## 2. Keybinds

| Default | Action |
| --- | --- |
| **I** | Open the NoLimitMeeps Aura settings screen |
| **K** | Toggle NoLimitMeeps Aura on/off |

Both are registered through `KeyBindingHelper` under the `NoLimitMeeps Aura` category, so they appear in
**Options → Controls → Key Binds** and can be rebound. Presses are drained with
`KeyMapping#consumeClick()`, which consumes one queued press per frame — holding a key never
re-triggers.

## 3. Settings (config/nolimitmeepsaura.json)

| Key | Default | Meaning |
| --- | --- | --- |
| `enabled` | `true` | Master switch (K) |
| `mobDetection` | `true` | Detection sub-switch |
| `ignorePlayers` | `true` | Always enforced; persisted for GUI parity |
| `minimumHeight` | `1.3` | Minimum real bounding-box height, blocks (0.5–4.0) |
| `detectionRange` | `32.0` | Radius in blocks (8–96) |
| `showIndicator` | `true` | Screen pointer |
| `showLine` | `true` | Dashed tracer |
| `detectHitboxes` | `true` | Draw entity boxes |
| `showKills` | `true` | Kill counter |
| `showHud` | `true` | HUD card visibility |
| `hudScale` | `1.0` | 0.5–1.75 |
| `hudOffsetX` / `hudOffsetY` | `6` / `6` | Card anchor |
| `autoMovement` | `true` | Human-like movement |
| `allowMultiplayer` | `false` | Opt-in: allow automated movement on a multiplayer connection (dev/test servers) |
| `survivalPriority` | `true` | Survival checks before tracking |
| `avoidWater` | `true` | Water / flowing water / waterlogged / rivers / lakes |
| `avoidLava` | `true` | Lava, magma, fire, campfire |
| `avoidCliffs` | `true` | Drops ≥ 3 blocks, unsupported columns |
| `retreatAtLowHealth` | `true` | Back off when health is critical |
| `minimumHealth` | `6.0` | Threshold in HP (1–20) |
| `kills` | `0` | Persisted counter |

A missing file is created with defaults. Unparsable JSON, wrong types, `null`s and out-of-range
numbers fall back per field rather than throwing.

## 4. Safety model

Priority order, highest first:

1. **Not alive / spectator / flying / sleeping / multiplayer without `allowMultiplayer`** → movement fully off.
2. **Standing in lava**, or **health ≤ `minimumHealth`** → retreat along the safest heading.
3. **Swimming** (`avoidWater`) → steer to the nearest dry, supported block; wait if there is none.
4. **Hazard ahead** → probe ±18°…±80° for a dry, supported corridor; if none exists, hold position.
5. Otherwise → follow the target.

Every probe reads `BlockState`, `FluidState` and collision shapes. Nothing is inferred from
textures, colours or names.

## 5. Building

Requires **JDK 21**. The Gradle wrapper (9.8.2) is bundled, so no Gradle install is needed:

```bash
cd mod
./gradlew build        # Windows: gradlew.bat build
```

The mod jar lands in `build/libs/nolimitmeepsaura-1.0.0.jar`.

> `gradle/wrapper/gradle-wrapper.jar` **is** included, and `gradle-wrapper.properties` points at the
> matching Gradle 9.8.2 distribution. If you ever want a newer Gradle, run
> `./gradlew wrapper --gradle-version <ver>` so the jar and the properties stay a matched pair.

### Building in IntelliJ IDEA (no terminal needed)

**The critical step:** open the folder that contains `build.gradle` — that is `mod/` in this repo, or
`nolimitmeeps-aura/` after unzipping. Opening the repository root or the zip's parent folder will look like it
worked but will not build the mod.

1. **Install JDK 21.** IntelliJ ships with a JBR, but Loom needs a real JDK. Get one from
   [Adoptium](https://adoptium.net/temurin/releases/?version=21) or use *File → Project Structure →
   SDKs → + → Download JDK → version 21*.
2. **File → Open…** → select `nolimitmeeps-aura/build.gradle` → **Open as Project** → **Trust Project**.
3. Let the **Gradle sync** finish. The first one downloads Minecraft 26.2, mappings and Fabric API —
   several minutes and roughly 1 GB, so it needs internet access.
4. **Check the Gradle JVM is 21:** *Settings → Build, Execution, Deployment → Build Tools → Gradle →
   Gradle JVM* → choose 21. A wrong JVM here causes `Unsupported class file major version`.
5. **Build the jar:** open the **Gradle** tool window (right edge) → *Tasks → build* → double-click
   **build**. (Or use the terminal tab: `./gradlew build`.)
6. **Collect the jar from `build/libs/nolimitmeepsaura-1.0.0.jar`.** In the Project view that is
   `mobassist → build → libs`.

Two gotchas when picking the file:

- Ignore `nolimitmeepsaura-1.0.0-sources.jar` in the same folder — it is source only, no classes.
- Ignore anything under `build/devlibs/` — those are un-remapped development jars that will not load
  in a normal Minecraft client. **`build/libs` is the one that works.**

### Test it before shipping the jar

Loom generates run configurations automatically. *Gradle → Tasks → fabric → **runClient*** launches a
real Minecraft 26.2 client with the mod loaded — much faster than copying jars into `mods/` each time.

### If the build fails

| Message | Cause and fix |
| --- | --- |
| `Unsupported class file major version` | Gradle JVM is not 21 — step 4 above. |
| `Could not resolve net.fabricmc:fabric-loom` | No network, or a proxy blocking `maven.fabricmc.net`. `settings.gradle` already declares the plugin repository. |
| `Could not resolve com.mojang:minecraft:26.2` | Metadata/mojang CDN blocked; check firewall or VPN. |
| `cannot find symbol` in `KeyMappingHelper` / `Hooks` / `MovementController` / `MobAssistScreen` | One of the four isolated adapters — see `COMPILE-CHECKLIST.md` for the drop-in replacement. |
| Sync hangs at "Downloading…" | *File → Invalidate Caches → Invalidate and Restart*, then re-sync. |

### Versions used

| Component | Version | Verified from |
| --- | --- | --- |
| Minecraft | `26.2` | `meta.fabricmc.net/v2/versions/game` (stable) |
| Fabric Loader | `0.20.1` | `meta.fabricmc.net/v2/versions/loader/26.2` |
| Fabric API | `0.154.2+26.2` | Fabric Maven `fabric-api/maven-metadata.xml` |
| Loom | `1.19.6` | Fabric Maven `fabric-loom/maven-metadata.xml` |
| Gradle | `9.8.2` (wrapper, bundled) | wrapper jar/properties pair from Fabric's example mod |
| Java | `21` | Minecraft 26.x class-file target |

Mappings are **Mojang official** (`loom.officialMojangMappings()`), so names are the game's
own (`ResourceLocation`, `MobCategory`, `GuiGraphics`) rather than Yarn names.

## 6. Installing

1. Install Fabric Loader 0.20.1 for Minecraft 26.2.
2. Drop `nolimitmeepsaura-1.0.0.jar` and [Fabric API](https://modrinth.com/mod/fabric-api) into `.minecraft/mods`.
3. Launch the Fabric profile.

## 7. Project structure

```
mod/
├── build.gradle
├── gradle.properties
├── settings.gradle
├── gradle/wrapper/gradle-wrapper.properties
└── src/main/
    ├── java/dev/mobassist/
    │   ├── MobAssist.java            loader entry + shared runtime state
    │   ├── MobAssistClient.java      client entry, keybinds, tick loop
    │   ├── MobAssistConfig.java      persistence (atomic, corruption-safe)
    │   ├── MobDetector.java          stateless hostile/height/range screening
    │   ├── MobTracker.java           nearest-target lock, smoothing, kill counter
    │   ├── MovementController.java   human-like steering, single-player only
    │   ├── SafetySystem.java         survival gate + detour search
    │   ├── TerrainScanner.java       block/fluid risk probing
    │   ├── MobAssistScreen.java      custom settings GUI
    │   ├── MobAssistHud.java         HUD card
    │   ├── MobOverlay.java           projected hitboxes, pointer, tracer
    │   ├── UiTheme.java              palette and drawing primitives
    │   ├── Hooks.java                Fabric HUD registration adapter
    │   └── KeyMappingHelper.java     Fabric keybinding adapter
    └── resources/
        ├── fabric.mod.json
        └── assets/nolimitmeepsaura/lang/en_us.json
```

No mixins: the mod touches no vanilla class directly, so it cannot conflict with other
client mods that patch the same targets.

## 8. Compatibility notes

Nothing here reads textures or player names, and detection is purely type-driven, so custom
mobs are covered as long as they implement `Enemy` or register a `MONSTER` spawn category —
which is how essentially every hostile modded mob is built.

**Scope:** automated movement is a single-player convenience feature. It is deliberately
inert on any multiplayer connection (`Minecraft#hasSingleplayerServer()`).


## Automatic cloud builds (GitHub Actions)

This project includes a GitHub Actions workflow at `.github/workflows/build.yml`.
After you upload the project to a GitHub repository, GitHub automatically builds
the mod on every push and pull request. You can also start a build manually:

1. Open the repository on GitHub.
2. Select **Actions**.
3. Choose **Build Minecraft Fabric mod**.
4. Select **Run workflow** if you want to start one manually.
5. Open the completed run and download the
   `nolimitmeeps-aura-fabric-jar` artifact.
6. Extract the downloaded artifact ZIP; the installable `.jar` is inside.

The workflow uses Java 21 and the project's bundled Gradle wrapper. The first
build downloads Gradle and the required Minecraft/Fabric dependencies, so it
needs internet access. The workflow builds the project; it does not install the
mod into your local Minecraft instance.
