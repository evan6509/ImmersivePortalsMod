# Required mixin application checks

Run `./gradlew checkServerMixins checkClientMixins` with Java 25. Add `--offline`
when the Minecraft, Fabric, Loom, and library dependencies are already cached.

Each task forks its own JVM, borrows the corresponding Loom run task's selected
runtime classpath and JVM setup, and replaces the Dev Launch Injector entrypoint
with the isolated verification helper. The helper reads processed main resources
and compiled main mixin annotations, selects required configs for that side,
initializes Fabric Knot, and loads their target classes without initializing
them. It does not call Minecraft's main method or create a window or world.
Client asset download and native extraction are not task prerequisites.

Reports are written to `build/mixin-preflight/server/report.tsv` and
`build/mixin-preflight/client/report.tsv`. Their `run` subdirectories contain
Fabric/Mixin logs and failed target dumps. A target-loading or bootstrap failure
fails the task; each fork has a two-minute task timeout.

The helper is in the `mixinAudit` source set and is excluded from the mod JAR and
sources JAR. Optional mixin configs are excluded. Config plugins still control
whether their mixins apply; an `APPLIED` target row means the target class was
defined successfully through Knot, not that a plugin selected every listed
mixin. Dependencies can execute `preLaunch` callbacks during Knot setup.

These checks establish required target transformation, including injection
validation performed by Mixin. They do not establish mod entrypoint startup,
target static initialization, portal rendering, dedicated-server world loading,
multiplayer behavior, or compatibility with optional mods. Continue with normal
`runServer` and `runClient` smoke tests and portal gameplay checks after these
checks pass. The tasks are explicit rather than part of `build` or `check`.

`./gradlew checkPortalCollisionGeometry` checks the portal-active swept AABB
math without starting Minecraft. It exercises fully clipped endpoints with an
active middle interval, diagonal motion, rotated clipping planes, thin overlaps,
partial blocks, fluid heights, and multiple ordered planes. It also compares
unclipped sweeps with Minecraft's AABB implementation. This establishes geometry
behavior only; it does not exercise block callbacks, entity movement, or a world.
