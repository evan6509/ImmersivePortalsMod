# Immersive Portals: port to Minecraft 26.2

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

Frame rate in natural terrain on that card with OpenGL, 1920x1080, view distance 12, with
other programs running (`-Pclient_play_smoke=terrain`, median of complete frames):

| Scene | Frames per second | Video memory used by the views |
|---|---|---|
| no portal | 144 | – |
| one portal | 108 | about 150 MB |
| two portals, one to the nether | 100 | about 250 MB |
| five portals | 75 | about 650 MB |
| portals removed again | 145 | mostly returned |

## Remaining work, in order

1. A real multiplayer test with two clients.
2. Longer normal play in a visible window: moving through natural terrain, large render
   distances, many portals. At most eight directly visible portals are drawn, nearest first.
3. Known drawing gaps: water and glass in front of a portal *inside* another portal's view
   are covered by it; fuse-view portals are not drawn; items, name tags, leashes and shadows
   of an entity standing in a portal are not cut at the portal plane.
4. Fabulous transparency, resizing the window with portals in view, and the rare failure
   cases of the retained-view replay (`client_target_resize_failure_smoke` is a draft that
   its own test setup blocks).
5. Optional Sodium, Iris and GravityChanger support. Portal views do not call the Iris view
   hooks yet, and none of the three was run with portals. The game still recommends Sodium to
   NVIDIA users in a chat message, which is premature until that works.
6. Graphics cards from other makers.
