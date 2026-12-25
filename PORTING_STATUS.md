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

All runtime evidence is from isolated headless clients with software OpenGL (Mesa
llvmpipe). It is not evidence for a real graphics card or for Vulkan.

- Build, and strict mixin preflight for the client and the server.
- One unrotated rectangular portal to another dimension or to the same dimension is drawn.
- Crossing a portal on foot and in a boat, including a rotated return portal.
- Block, light, sign and entity updates through a portal.
- Audit repairs marked as runtime-verified in `AUDIT_REPAIRS.md`.

## Remaining work, in order

1. Portals in normal play: several portals in view, rotated, mirrored, scaled and
   non-rectangular portals, view bobbing, water and glass in front of a portal.
2. Third-person and GUI views through portals.
3. A real graphics card test, then a real multiplayer test.
4. Performance: many portals and large render distances.
5. Rare failure cases of the retained-view replay (failed resize, repeated extraction).
6. Optional Sodium, Iris and GravityChanger support.
