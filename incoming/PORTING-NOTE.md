# Porting setup: already in place, nothing to do (2026-11-27)

Hearthold was generated from the updated template, so it already has the easy-porting setup:
- `gradle.properties`: `minecraft_dependency=~26.3` is what fills `"minecraft"` in `fabric.mod.json`.
- `build.gradle`: `processResources` expands it, and `tasks.test` passes it to `ModMetadataTest`.
- `src/test/java/ModMetadataTest.java` fails if the two ever drift apart.

When a new MC version ships, run `Desktop\MOdddd\scripts\port-all.ps1 -Mc <ver> -FabricApi <ver>`.
It covers Hearthold too, but only after Hearthold is a git repo with a clean working tree; until then
the script still updates its properties, but it can't create a branch for them.
Delete this note whenever you like.
