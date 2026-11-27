# Hearthold

Fabric mod for **Minecraft 26.3** (Java 25, unobfuscated Mojang names, no mappings).

| Component | Version |
|---|---|
| Minecraft | 26.3 |
| Fabric Loader / API | 0.20.1 / 0.166.2+26.3 |
| Fabric Loom / Gradle | 1.19.4 / 9.8.2 |
| PocketCanvasCore | 1.0.0+26.3 (nested in the jar) |
| PocketUICore | 1.16.0+26.3 (nested in the jar) |
| Mod Menu | 21.0.1 (dev-only, never shipped) |
| JUnit | 6.1.3 |

## Commands (PowerShell)

| Task | Command |
|---|---|
| Build + unit tests | `.\gradlew.bat build` |
| Unit tests only | `.\gradlew.bat test` |
| Launch the dev client | `.\gradlew.bat runClient` |
| In-game smoke test | `.\gradlew.bat runClientGameTest` |
| Everything, one-line results | `.\scripts\verify.ps1` (`-SkipGameTest`, `-NoDaemon`) |

`runClientGameTest` starts a real client window, joins a world, drives input and takes
screenshots in `build\run\clientGameTest\screenshots\`. It exits on its own (about 1.5 minutes).

## Layout

- `src/main`: common code. `src/client`: client-only code (incl. the gametest, `ExampleCanvasScreen`, `ExamplePocketScreen`).
- `src/test`: JUnit tests for pure logic. Write the test first, watch it fail, then implement.
- Mixins: `*.mixins.json` use `defaultRequire: 1`, so a mixin that fails to apply fails the boot.

## Porting to a new Minecraft version

All version pins live in `gradle.properties`. `fabric.mod.json` reads its `"minecraft"` range from
`minecraft_dependency`, so a port needs no source edits beyond real API breaks.
`ModMetadataTest` fails if the two ever drift apart.

From the template folder (`Desktop\MOdddd`), port every mod at once:

```powershell
.\scripts\port-all.ps1 -Mc 26.4 -FabricApi 0.170.0+26.4            # add -Loader / -Loom if Fabric says so
.\scripts\port-all.ps1 -Mc 26.4 -FabricApi 0.170.0+26.4 -Only farmhand   # one mod
```

Each mod gets a branch `mc/<version>`, updated properties, and a build. The script prints PASS/FAIL per
mod with the first compile errors, and lists other deps still pinned to the old version (sgui, Pocket
libs, Controlify). It skips mods with uncommitted changes and never commits; fix the FAILs, bump README
version text, run `.\scriptserify.ps1`, then commit and push.

## Notes

- **Java 25 is required.** Point Gradle at it once per machine in `~/.gradle/gradle.properties`:
  `org.gradle.java.home=C:/Program Files/Java/jdk-25.0.2`
- **PocketCanvasCore and PocketUICore come from `~/.m2`** (`mavenLocal`), not a remote repo. Both were
  ported to 26.3; the patches against the original sources are in `docs/pocket-26.3-port/`.
- **26.3 input differences (PocketUICore):** Minecraft moved from GLFW to SDL3. Use `PocketKeys.*`
  (maps to `InputConstants`) instead of GLFW constants; left mouse button is `1`, not `0`; open screens
  with `Minecraft.getInstance().gui.setScreen(...)`. Gamepad support goes through SDL and is guarded, so a
  missing controller never crashes the client. It is only unit-tested against a fake backend (no real
  controller test yet); Controlify has no 26.x release.
- The dev client uses software OpenGL on some machines, so startup is slow. That is expected.
- GitHub Actions runs on manual dispatch only (runners cannot see the local Pocket artifact).

## License

CC0-1.0, like the Fabric example mod this started from.
