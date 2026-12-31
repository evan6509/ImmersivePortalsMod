# Immersive Portals for Minecraft 26.2 through 26.4.1

## Supported Fabric builds

The default project targets 26.2. Use [the build guide](README.md#isolated-targets)
for the other three versions. Each JAR requires its exact Minecraft version.

| Minecraft | Client mixin targets | Server mixin targets | Optional mods (client) | Prior Vulkan fuse, vanilla / Sodium |
| --- | ---: | ---: | ---: | --- |
| 26.2 | 120/120 | 66/66 | 122/122 | Passed / passed |
| [26.3](versions/26.3/README.md) | 119/119 | 66/66 | 121/121 | Passed / passed |
| [26.4](versions/26.4/README.md) | 119/119 | 65/65 | 121/121 | Passed / passed |
| [26.4.1](versions/26.4.1/README.md) | 118/118 | 65/65 | 120/120 | Passed / passed |

The optional preflight loads Sodium, Iris and Gravity Changer together.
All versions passed the standalone checks, including 666 camera assertions,
54 clipping assertions and the [portal regression suite](scripts/mixin-preflight.md).
The latest changes cover cluster UUID migration, ordered mounted transfers,
per-view chunk updates, terrain distance and view resource lifetime. The new
client smoke scenarios still need a headless game run. The graphics results
below predate these changes.

Isolated singleplayer worlds on an RTX 2070 SUPER passed
the eight fuse image checks and disconnect cleanup with and without Sodium. The
expanded vanilla test passed ten checks on each version. Its two additional checks
track the End marker, which moved about 67 pixels vertically. The Sodium captures
showed the same movement. Both standalone shader paths passed on Mesa llvmpipe.

The later ports have focused runtime coverage. The older gameplay, performance
and recovery results below apply to 26.2 only. No two-client multiplayer or
live portal tests with Iris or Gravity Changer were performed for these ports.

## Minecraft 26.2 history

This page is the short current status. The detailed history of the two development
lines is in git: `git show 4af2419:PORTING_STATUS.md` (rendering work) and
`git show 89ee041:PORTING_STATUS.md` (audit work). The 26 audit findings are tracked in
[AUDIT_REPAIRS.md](AUDIT_REPAIRS.md); how to run the checks is in
[scripts/mixin-preflight.md](scripts/mixin-preflight.md).

## How the two lines were combined

The rendering engine comes from the GitHub line (`PortalViewState`, `SinglePortalView`,
retained-view replay), because it had runtime evidence of a portal on screen. The other
engine (`RenderViewResources`, `PortalGpuRenderer`) never drew a portal in its integrated
test and was removed; it is still in git at `89ee041`. All gameplay, networking, persistence
and command repairs come from the local audit line.

## Works, with evidence

The runtime evidence is from isolated headless clients. Everything below ran with software
OpenGL (Mesa llvmpipe). Items marked **GPU** also ran on an NVIDIA RTX 2070 SUPER (driver
595.99.02) with both OpenGL and Vulkan. AMD, Intel, other systems and a visible window were
not tested.

- Build, and strict mixin preflight for the client and the server.
- **GPU** Portals in normal play: several in view at once, plain, turned, scaled, round and mirror
  portals, to another or the same dimension, with glass in front and behind an open screen.
- **GPU** Portals seen through portals, up to three deep, including siblings that overlap.
- **GPU** Lighting a nether portal, seeing the Nether in it, walking through, looking back and
  returning. The first frames after a crossing already show the new surroundings.
- **GPU** Third person with the camera behind a portal, and world views inside a GUI.
- **GPU** Crossing in a boat, including a rotated return portal.
- **GPU** Block, light, sign and entity updates through a portal; renderer reload; cleanup.
- A separate dedicated server with one client over local TCP: joining, a block change seen
  through a portal, walking through, disconnecting.
- Recovery after an exception while a view is extracted, drawn or allocated, up to three deep.
- Audit repairs marked as runtime-verified in `AUDIT_REPAIRS.md`.

**Sodium** 0.9.1 for 26.2 works with portals, and its support is in the default build. With it
installed, all checks marked **GPU** ran with software OpenGL; normal play, the
nether round trip and the camera views also ran on the card with OpenGL and Vulkan. Older Sodium
versions are refused. The recovery checks after an exception mostly test vanilla's terrain lists,
which Sodium replaces, and were not repeated.

Frame rate in natural terrain on that card with OpenGL, 1920x1080, view distance 12, with
other programs running (`-Pclient_play_smoke=terrain`, median of complete frames, one run each,
so differences of about 10% mean little):

| Scene | Without Sodium | With Sodium | Video memory used by the views |
|---|---|---|---|
| no portal | 147 | 176 | – |
| one portal | 176 | 156 | about 150 MB |
| two portals, one to the nether | 176 | 159 | 250 to 360 MB |
| five portals | 129 | 119 | 650 to 890 MB |
| portals removed again | 156 | 196 | mostly returned |

### Fuse views on 26.2

The isolated `client_play_smoke=fuse` run passed all eight pixel checks and disconnect
on an RTX 2070 SUPER with Vulkan (595.112.07), both vanilla and Sodium 0.9.1.
The same checks passed on Mesa llvmpipe OpenGL 4.5 without Sodium.
The scene checks local terrain on both sides of a virtual wall, empty sky, a nested
rotated and scaled view, floor and ceiling stack connectors, and both 96× End modes.
The off-center lime marker moved from (412, 268) to (440, 335) in both Vulkan runs.
The updated test checks this movement automatically. A fresh vanilla Vulkan run
passed all ten checks (marker y=268.5 to y=335.2) and disconnect. This covers the two
stack directions independently, without crossing between them. Both shader variants
also passed a standalone OpenGL depth and color check. The camera and clipping checks
passed 666 and 54 assertions respectively. See [the test instructions](scripts/mixin-preflight.md#fuse-view-regression).

## Remaining work, in order

1. A real multiplayer test with two clients.
2. Longer normal play in a visible window: moving through natural terrain, large render
   distances, many portals. At most eight root views are drawn. Crowded scenes give
   lower priority to openings covered by opaque blocks, then use distance within each group.
3. Known drawing gaps: water and glass in front of a portal *inside* another portal's view
   are covered by it. Items, name tags, leashes and shadows
   of an entity standing in a portal are not cut at the portal plane.
4. Fabulous transparency, resizing the window with portals in view, and the rare failure
   cases of the retained-view replay. The revised `client_target_resize_failure_smoke`
   uses the GameTest virtual window and needs a live same-size retry check.
5. Optional Iris and GravityChanger support. Retained views now enter, restore and close Iris pipelines.
   Live portal tests with both integrations are still needed.
6. Graphics cards from other makers.
