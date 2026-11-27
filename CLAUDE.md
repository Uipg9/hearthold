# Hearthold: working notes for Claude

- Minecraft 26.3 Fabric mod. Java 25. Unobfuscated: use Mojang names, never add mappings/yarn.
- Porting to a new MC version: only edit `gradle.properties` (`minecraft_version`, `minecraft_dependency`,
  `fabric_api_version`); never hardcode the version in `fabric.mod.json`. Bulk port: template `scripts\port-all.ps1`.
- TDD: write a failing JUnit test in `src/test` first, then implement. Pure rules live in `core/` (no Minecraft
  imports) and are unit-tested; Minecraft glue is checked in `src/client/.../HeartholdClientGameTest.java`.
- Shell is Windows PowerShell: use `.\gradlew.bat`. Filter Gradle output to errors only.
- Verify with `.\scripts\verify.ps1` (build + unit tests + client gametest). Read the gametest
  screenshots in `build\run\clientGameTest\screenshots\` to check what actually rendered.
- Never kill processes to stop the client: `runClientGameTest` exits by itself.
- Hard dependency: Villager Pickup, compiled from `libs/villagerpickup-<ver>.jar` (not on maven). Update the jar
  and `villagerpickup_version` together. Citizens are linked by the `CitizenTag` attachment, not entity UUID
  (Villager Pickup drops the UUID on capture).
- Menu is sgui (server-side, like Shopkeeper); `setLockPlayerInventory(true)` is required.
- No new items/blocks/mobs: ledger = written book, rod = stick, both tagged in CUSTOM_DATA.
- `incoming/` is where Brian drops notes/changes for Claude; check it at the start of a session.
- Mod Menu is dev-only (`localRuntime`); do not make it a hard dependency.
