# Compile checklist — NoLimitMeeps Aura / Minecraft 26.2

This file records **what is verified** and **what is still a guess**, so a failing build can be
diagnosed quickly instead of by trial and error.

## 0. What the build has actually established

`gradlew.bat build` was run on Windows with JDK 25. It got **past** Gradle bootstrap, plugin
resolution and project configuration — `Fabric Loom: 1.19.6` loaded and the root project configured —
then stopped at Minecraft setup:

```
FAILURE: Build failed with an exception.
* What went wrong:
A problem occurred configuring root project 'nolimitmeeps-aura'.
> Failed to setup Minecraft, java.lang.RuntimeException: Failed to find official mojang mappings for 26.2
```

So Gradle 9.8.2, the wrapper, JDK 25, the Loom plugin and the Fabric repository are all **confirmed
working**. The failure was one bad line — `mappings loom.officialMojangMappings()` — now removed.

## 1. Mappings: there is no `mappings` line, and that is correct

Two verified reasons:

* `piston-meta.mojang.com/.../26.2.json` → `downloads` contains only `client` and `server`.
  The `client_mappings` entry exists for 1.21.11 and older and is **absent** for 26.x, so
  `loom.officialMojangMappings()` has nothing to download.
* Yarn's newest published build is `1.21.11+build.6` — no Yarn mapping exists for 26.x either.

Minecraft 26.x ships deobfuscated, so the game's own names resolve directly with no mapping layer.
Fabric's own `fabric-example-mod` for MC 26.3 declares no `mappings` line and uses plain
`implementation` rather than `modImplementation`, and this build now matches it.
**Do not re-add a mappings line.**

## 2. APIs verified against Fabric API 0.161.0+26.2 and Fabric's 26.2 docs reference mod

Every item below was read out of Fabric's own published source or its versioned 26.2 documentation,
not inferred.

| Concern | 26.2 reality | Where it lives here |
| --- | --- | --- |
| GUI drawing class | `net.minecraft.client.gui.GuiGraphicsExtractor` (`GuiGraphics` removed) | `UiTheme`, `MobAssistScreen`, `MobAssistHud`, `MobOverlay` |
| Text drawing | `graphics.text(font, text, x, y, color, shadow)` (`drawString` gone) | `UiTheme.drawText` + call sites |
| Retained shapes | `fill`, `outline`, `fillGradient`, `enableScissor`/`disableScissor` still present | `UiTheme`, `MobOverlay` |
| HUD registry package | `net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry` (moved — used to be `...rendering.v1.HudElementRegistry`) | `Hooks` |
| HUD element method | `void extractRenderState(GuiGraphicsExtractor, DeltaTracker)` | `Hooks` lambda |
| HUD insertion | `addLast(Identifier, HudElement)`, also `attachElementBefore/After`, `VanillaHudElements` | `Hooks` |
| Identifier | `net.minecraft.resources.Identifier` with `fromNamespaceAndPath` / `withDefaultNamespace` (`ResourceLocation` renamed) | `Hooks`, `Keybinds` |
| Keybind helper | `net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper` (was `...keybinding.v1.KeyBindingHelper`) | `Keybinds` |
| KeyMapping constructor | `(String, InputConstants.Type, int, KeyMapping.Category)` | `Keybinds` |
| Key category | `KeyMapping.Category.register(Identifier)` — a **registered object**, not a string | `Keybinds.category()` |
| Screen draw hook | `extractRenderState(GuiGraphicsExtractor, int mouseX, int mouseY, float delta)` (was `render`) | `MobAssistScreen` |
| Opening/closing screens | `Minecraft.getInstance().gui.setScreen(...)` / `.gui.setScreen(null)` | `MobAssistClient`, `MobAssistScreen` |
| Widget draw hook | `extractWidgetRenderState(...)` | not used (custom-drawn rows) |
| Client tick | `ClientTickEvents.END_CLIENT_TICK` — unchanged | `MobAssistClient` |

Two implementation notes that follow from the above:

* `Keybinds` is deliberately **not** named `KeyMappingHelper`. Fabric's helper has that exact simple
  name, and a class whose own name collides with a single-type import of another class is illegal Java.
* The `is a screen already open?` guards were dropped from the key handlers. Vanilla does not poll key
  mappings while a screen has focus, so `consumeClick()` cannot fire there; removing the guard also
  removes a dependency on the internal current-screen field.

## 3. Still unverified — expect errors here first

These call sites could **not** be confirmed from public 26.2 sources. Each is deliberately isolated to
one line or one file so a fix stays local.

| Call site | File | If it fails, use instead |
| --- | --- | --- |
| `minecraft.mouseHandler.isLeftPressed()` | `MobAssistScreen.pollInput` | Override `mouseClicked`/`mouseDragged` (26.2 passes a `MouseButtonEvent` for clicks, see `ScreenMouseEvents`), or use `ScreenMouseEvents.beforeMouseClick(screen)` |
| `minecraft.options.hideGui` | `MobAssistHud`, `MobOverlay` | `minecraft.gui.isHidden()` (Fabric's 26.2 javadoc refers to `Hud#isHidden()`) |
| `minecraft.options.keyUp/keyJump/keySprint.setDown(...)` | `MovementController.press/releaseMovement` | `KeyMapping.setDown` is long-stable; if renamed, drive the input field instead |
| `minecraft.options.fov().get()` | `MobOverlay.project` | keep the FOV maths but read the option through its accessor |
| `minecraft.getWindow().getGuiScaledWidth/Height()` | `MobOverlay.render` | `graphics.guiWidth()` / `graphics.guiHeight()` if the extractor exposes them |
| `minecraft.hasSingleplayerServer()` | `SafetySystem.evaluate` | `minecraft.getSingleplayerServer() != null` |
| `player.getFoodData().getFoodLevel()` | `MovementController.tick` | unchanged since 1.11, but listed for completeness |

## 4. Deliberately avoided APIs

These were the highest-risk ones for a version port and are **not** used anywhere:

| Avoided | Used instead |
| --- | --- |
| `Tesselator` / `VertexConsumer` line submission | 2D projection + `graphics.fill` |
| `RenderSystem` state and GUI `PoseStack` transforms | coordinate arithmetic (`hudScale`) |
| `WorldRenderEvents` | HUD-layer overlay |
| `HudRenderCallback` | `HudElementRegistry` |
| Mixins / accessors | public Fabric API + vanilla fields only |
| `KeyBindingHelper` (old package) | `KeyMappingHelper` from `...client.keymapping.v1` |

## 5. Registry lookup — `MobTracker.targetRegistryName()`

```java
BuiltInRegistries.ENTITY_TYPE.getKey(entity.getType())
```

Only used by a debug accessor, never for detection. Detection uses `Enemy`,
`MobCategory.MONSTER`, `getBoundingBox()` and `getType().getCategory()`.
Entity lookup in the kill heuristic uses `level.getEntitiesOfClass(...)` over a bounded box rather than
a render-list accessor, because the spatial lookup is the long-stable public API.

## 6. Build order

1. `gradlew.bat --stop`, delete `build\` and `.gradle\` (the earlier run left a disowned cache lock).
2. `gradlew.bat build --stacktrace`
3. Read the **first** `error:` block. `cannot find symbol` with a `location:` line names the exact
   class and file — that maps straight onto section 2 or 3 above.
4. Repeat. Jar lands at `build/libs/nolimitmeepsaura-1.0.0.jar`.
