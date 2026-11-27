# TODO: bump Fabric API + Loom (2026-11-27)

All the other mods were bumped on 2026-11-27. Hearthold was skipped because it had uncommitted work.
MC stays on 26.3 (still the latest stable; 26.4 is only at pre-release).

In `gradle.properties`:
- `fabric_api_version=0.166.2+26.3` -> `0.167.0+26.3`
- `loom_version=1.19.4` -> `1.19.6`
- `loader_version=0.20.1` is already the latest; leave it.

Easiest way: commit your current work first, then from `Desktop\MOdddd` run:

```powershell
.\scripts\port-all.ps1 -Mc 26.3 -FabricApi 0.167.0+26.3 -Loom 1.19.6 -NoBranch -Only hearthold -SkipTemplate
```

It edits the properties and builds; it does not commit. Check the build passes, then commit + push.

---

# Porting setup: already in place

Hearthold was generated from the updated template, so it already has the easy-porting setup:
- `gradle.properties`: `minecraft_dependency=~26.3` is what fills `"minecraft"` in `fabric.mod.json`.
- `build.gradle`: `processResources` expands it, and `tasks.test` passes it to `ModMetadataTest`.
- `src/test/java/ModMetadataTest.java` fails if the two ever drift apart.

When a new MC version ships, run `Desktop\MOdddd\scripts\port-all.ps1 -Mc <ver> -FabricApi <ver>`.
Delete this note once the bump above is done.
