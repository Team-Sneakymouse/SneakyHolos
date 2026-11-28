# SneakyHolos

A high-performance holographic UI library for Minecraft (Paper), designed to render complex interactive interfaces using NMS-based displays with zero-raycast click detection.

## Features

- **NMS Display Entities**: Smooth, packet-based rendering using `TextDisplay` and `ItemDisplay`.
- **Zero-Raycast Interaction**: Per-player virtual `Interaction` entities allow for precise, high-performance click detection without server-side raycasting.
- **HoloTrigger System**: A generalized world-based trigger system to manage interaction points for HUDs and other virtual elements.
- **Netty Packet Interception**: Low-level packet listeners handle interactions with virtual entities efficiently.
- **Declarative API**: Build HUDs with simple, lambda-based click callbacks.
- **Version Independent API**: Core logic is abstracted from NMS, allowing for easy version support.

## Usage

### 1. Initialize Controller
```kotlin
val holoController = HoloController(plugin, HoloHandler262(plugin.name))
holoController.start()
```

### 2. Create a Button
```kotlin
val button = HoloButton(
    text = "<gold>Click Me!",
    location = player.location.add(0.0, 2.0, 0.0),
    onClick = { player, backwards -> 
        player.sendMessage("Button clicked! Backwards: $backwards")
    }
)
```

### 3. Open a HUD
```kotlin
val hud = HoloHUD(player, mannequinId, holoController.handler)
hud.addButtons(listOf(button))
holoController.openHud(hud)
```

### 4. Eye-anchored panels: `HoloWheel`

A ring of buttons around the viewer's crosshair (SneakyMobile's quick wheel, SneakyHorses' trick wheel, or any radial
menu). A button is an item icon with a label under it, or, with a null icon, just its label. It opens in front of where the player looks, keeps that angle, and follows their eyes as they walk: every
display rides one invisible anchor, so following is one teleport packet per tick while they move. Hover is by gaze
(the crosshair's angle on the ring, `util/HoloRadialLayout`, with a dead zone in the middle); the hovered slot grows
and changes label and background, interpolated over `Style.interpolationTicks`. Java-callable.

```java
List<HoloItemButton> slots = new ArrayList<>();
slots.add(new HoloItemButton("camera", cameraIcon, Component.text("Camera"), hotLabel,
        (player, backwards) -> { controller.closePanel(player.getUniqueId(), HoloCloseReason.PICKED); startCamera(player); },
        (player, hovered) -> { /* a tick sound */ }));
slots.add(null); // a gap
HoloWheel wheel = new HoloWheel(player, controller.getHandler(), slots, Component.text("Phone"),
        new HoloWheel.Style(), (player, reason) -> { /* closed: PICKED, CANCELLED, SNEAK, DRIFT, TIMEOUT, ... */ });
wheel.setKeepOpen(p -> stillHoldingTheThing(p));
controller.openPanel(wheel);
// a key the controller doesn't see (F): wheel.press(false) uses the hovered slot, false if none
```

Live text: `wheel.setOnTick(w -> ...)` runs every tick while open; from there (or anywhere) `w.setCentre(text)` and
`w.setLabel(slot, label, hotLabel)` change the centre and a slot's labels. Both send nothing when the text is
unchanged, and only change a centre or label the wheel was opened with.

The controller ticks open panels, closes them on sneak, drift, world change, timeout, quit and shutdown, routes clicks
(the hovered slot wins; Netty interact packets plus Bukkit's interact, swing and attack events at LOWEST), and while a
panel is open, or for `clickGuardTicks` after it closes, cancels the viewer's clicks so nothing behind it gets them.
`controller.isBusy(player)` says so for listeners that run on cancelled events.

## Shading into a plugin

SneakyHolos is a library, not a plugin. Shade it with relocation (and the Kotlin stdlib), for example:

```kotlin
implementation("io.github.team-sneakymouse:sneakyholos:<version>") { isTransitive = false }
// shadowJar { relocate("com.sneakymouse.sneakyholos", "com.example.myplugin.libs.sneakyholos") }
```

Several plugins can each run their own copy: entity ids come from the server's counter, and each copy's click listener
has its own Netty handler name, `sneakyholos_listener/<owner>`. Pass your plugin's name as the owner,
`HoloHandler262(plugin.name)`; without one it's the handler's (relocated) class name.

## Module Structure

- **`HoloHandler`**: Interface for version-specific NMS operations.
- **`HoloButton`**: Definition of individual UI elements.
- **`HoloHUD`**: Manager for a collection of buttons visible to a single player.
- **`HoloController`**: Central hub for HUD lifecycle, triggers, and packet routing.
- **`HoloTrigger`**: World-based interaction points.
- **`HoloPanel`** / **`HoloWheel`**: per-player panels not tied to a mannequin; `HoloWheel` is the eye-anchored ring of `HoloItemButton`s.
- **`util/HoloRadialLayout`**: ring maths (slot positions, which slice the crosshair is on), next to `util/HoloGridBuilder`.

## Standalone Development

To build the library on its own:
```bash
./gradlew build
```

Versions use `yyyy.MM.dd-<12-character Git hash>`, with the date taken from the commit timestamp in UTC. Gradle derives this automatically and names the JAR `SneakyHolos-<version>.jar`. Builds require a Git checkout.

## Integration

Within the HoloUX workspace, keep the project dependency:
```kotlin
dependencies {
    implementation(project(":SneakyHolos"))
}
```

## Maven publication

Publishes `io.github.team-sneakymouse:sneakyholos` (the library JAR) to `https://maven.sneakyrp.com/sneakymouse`.

Earlier releases used the misspelled artifact ID `sneakholos`. Those releases remain available at their original coordinates. Consumers should switch to `sneakyholos` only after a corrected release has been published, using that release's explicit version; old versions are not moved to the new artifact ID. The HoloUX workspace project dependency is unchanged.

In `~/.gradle/gradle.properties` (or via `ORG_GRADLE_PROJECT_*` env vars):

```properties
sneakyrpUsername=YOUR_UPLOAD_USERNAME
sneakyrpPassword=YOUR_UPLOAD_TOKEN
```

For Reposilite, `sneakyrpUsername` is the token name and `sneakyrpPassword` is its generated secret. Never commit the token.

```bash
./gradlew publishMavenPublicationToSneakyrpRepository
```

GitHub Actions builds and publishes on every push to `main` (Java 25). Credentials come from Infisical (`lords-of-minecraft` / `prod` / `/Maven`) via OIDC. Set `INFISICAL_IDENTITY_ID` and `INFISICAL_DOMAIN` as GitHub Actions secrets for this repository, and allow this repo's `main` branch on the identity's OIDC policy.
