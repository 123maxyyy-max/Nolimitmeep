# Compile checklist — NoLimitMeeps Aura 1.0.0 / Minecraft 26.2

This project was authored **without** a JDK or shell available, so `gradle build` has **not** been
run. Everything below is the exact list of version-sensitive call sites, how to verify each one, and
what to change if the mapping differs. All of them are isolated in adapter classes on purpose.

## 0. Pins (verified 2026-11-28)

```
minecraft_version=26.2          # meta.fabricmc.net/v2/versions/game  (stable)
loader_version=0.20.1           # meta.fabricmc.net/v2/versions/loader/26.2
fabric_version=0.154.2+26.2     # maven.fabricmc.net fabric-api metadata
loom_version=1.19.6             # maven.fabricmc.net fabric-loom metadata
gradle 9.8.2 (wrapper jar bundled), Java 21
mappings: loom.officialMojangMappings()
```

## 1. Keybind construction — `KeyMappingHelper.java`

```java
new KeyMapping(translationKey, defaultKeyCode, MobAssistClient.KEY_CATEGORY)
```

*Expected:* 3-arg `(String, int, String)` constructor available.
*If it moved to registered categories* (`KeyMapping.Category` / `KeyMapping.Category.register`),
change only this file:

```java
KeyMapping.Category category = KeyMapping.Category.register(
        ResourceLocation.fromNamespaceAndPath("mobassist", "main"));
KeyMapping mapping = new KeyMapping(translationKey, defaultKeyCode, category);
```

Everything else calls `KeyMappingHelper.register(...)`.

## 2. HUD registration — `Hooks.java`

```java
HudElementRegistry.addLast(ResourceLocation.fromNamespaceAndPath("mobassist", "overlay"),
        (graphics, tickCounter) -> { ... });
```

*Expected:* `HudElement` functional interface with `void render(GuiGraphics, RenderTickCounter)`.
*If* the lambda is rejected because the interface returns `boolean`, add `return false;`.
*If* `HudElementRegistry` is absent, fall back to the older callback:

```java
HudRenderCallback.EVENT.register(MobAssistHud::render);
```

Only this file changes; `MobAssistHud` / `MobOverlay` never touch Fabric.

## 3. Screen input signatures — `MobAssistScreen.java`

```java
protected void init()
void render(GuiGraphics, int mouseX, int mouseY, float partialTick)
boolean mouseClicked(double, double, int)
boolean mouseDragged(double, double, int, double, double)
boolean mouseReleased(double, double, int)
boolean keyPressed(int, int, int)
boolean isPauseScreen()
```

These are the long-standing `Screen` overrides. If 26.2 routes input through event records
(`MouseButtonEvent`, `KeyEvent`), the four input methods are the only ones to adapt — they are
grouped under the `// input` banner at the bottom of the file.

## 4. Registry lookup — `MobTracker.targetRegistryName()`

```java
BuiltInRegistries.ENTITY_TYPE.getKey(entity.getType())
```

Only used for a debug accessor, never for detection. Detection uses `Enemy`,
`MobCategory.MONSTER`, `getBoundingBox()` and `getType().getCategory()` — all stable.

## 5. Deliberately avoided APIs

These were the highest-risk ones and are **not** used anywhere:

| Avoided | Used instead |
| --- | --- |
| `Tesselator` / `VertexConsumer` line submission | 2D projection + `GuiGraphics.fill` |
| `RenderSystem` state and `MatrixStack` (GUI) | coordinate arithmetic (`hudScale`) |
| `WorldRenderEvents` | HUD-layer overlay |
| `HudRenderCallback` | `HudElementRegistry` |
| Mixins / accessors | public Fabric API + vanilla fields only |
| Yarn names (`ResourceLocation` vs …) | official Mojang mappings throughout |

So if a rendering-pipeline revision lands, the mod still draws: the overlay and HUD are pure 2D.

## 6. Build

```bash
cd mod
./gradlew build              # bundled wrapper; gradlew.bat on Windows
# -> build/libs/nolimitmeepsaura-1.0.0.jar
```

`gradle/wrapper/gradle-wrapper.properties` and the bundled `gradle-wrapper.jar` are a matched
9.8.2 pair; only replace them together (`./gradlew wrapper --gradle-version <ver>`).

## 7. Runtime smoke test after a successful build

1. Launch, join a single-player world at night (or `/summon zombie`).
2. `I` → panel opens, toggles animate, sliders drag, `Done` closes.
3. `K` → HUD card flips ON/OFF; re-open GUI and confirm switches match.
4. `config/nolimitmeepsaura.json` exists and mirrors the GUI exactly.
5. `Zombie` (1.95 m) passes 1.3 m; `Spider` (0.9 m) is filtered out; raise the slider above 1.95
   and the zombie drops out.
6. Walk to a river with auto movement on: the player stops at the bank rather than entering.
7. Multiplayer join with `allowMultiplayer` off: auto movement reports `MP blocked` and never
   presses a key. Switch `Allow Multiplayer` on and it drives normally.
