# Agent instructions

These instructions apply to the entire project. Read this file before making changes.

## Required change history

Every change must be recorded in the root `changelog.md` in the same task. This includes source code, resources, dependencies, build configuration, tests, documentation, and changes to these instructions. The file follows [Keep a Changelog 1.1.0](https://keepachangelog.com/en/1.1.0/).

- Keep the Keep a Changelog skeleton: `# Changelog`, a short intro, `## [Unreleased]` first, then `## [<version>] - YYYY-MM-DD` release sections. Use only the defined change-type headings: `### Added`, `### Changed`, `### Deprecated`, `### Removed`, `### Fixed`, `### Security`. Omit headings with no entries and do not invent new ones.
- Record unreleased work as a bullet under the change type that best matches its dominant effect, with the newest bullet first within each heading. A task that spans several types still gets one bullet under its dominant type.
- A single bullet may cover related edits, but list every changed file and explain what changed and why. Include the changelog update itself; no separate recursive entry is needed.
- Record the checks performed and their results. If a build, automated test, or manual check was not run, say so and explain why. Never claim a check passed unless it was run successfully.
- Preserve existing history. Do not invent entries or model attribution for work that predates the changelog. Correct inaccurate entries explicitly rather than silently rewriting history.
- When a release is published, move its bullets from `[Unreleased]` into a dated `## [<version>]` section using the version from `gradle.properties`. Version comparison link references are optional and currently omitted because this workspace is not a Git checkout with a public repository URL.
- Before finishing, confirm that all files changed during the task are covered and that each change has model attribution.

## Model attribution

Every changelog bullet must state which model made the change, so readers can separate human edits from model edits and see which model produced which behavior. This applies to all change types, not only source code.

- Add a nested `- Model: <model name> (\`<provider/model ID>\`).` line to every bullet. Keep it even when the task is documentation-only.
- Use the identity reported by the environment: model name plus provider and model ID. If an ID is unavailable, write `Unknown (model identity unavailable)` rather than guessing.
- When several models contribute to one task, attribute each file separately with `Model: <identity>` at the end of that file's line, and record each model on the entry-level `Model:` line.
- Use your own identity for new changes. Do not copy the model line from an earlier entry.
- Use `Human` for changes made by a person. Preserve existing attribution in older entries; correct inaccurate attribution explicitly instead of rewriting it silently.
- Never claim a check passed unless it was run. State omitted checks and why.

Use this bullet format under the matching change-type heading:

```markdown
### Fixed

- **YYYY-MM-DD - Brief description.**
  - `path/to/file`: What changed and why.
  - `changelog.md`: Recorded this task and its model attribution.
  - Model: <model name> (`<provider/model ID>`).
  - Validation: <commands or checks and their results; omitted checks with reasons>.
```

## Project overview

Auto Eyes is a client-only Fabric mod that automatically measures thrown Eyes of Ender and reports likely stronghold locations in Minecraft chat. It uses a Bayesian solver inspired by Ninjabrain Bot. There is no external bot process or server component in this codebase.

The default local build targets Minecraft 26.2 and Java 25. Dependency versions and the mod version live in `gradle.properties`. `build.gradle` uses Fabric Loom's non-remapping plugin because Minecraft 26.1+ is unobfuscated; do not introduce an older Yarn/remapping setup by assumption. The wrapper selects Gradle 9.8.2.

## Source map

All Java source is in `src/main/java/com/autoeyes/`.

| File | Responsibility |
| --- | --- |
| `AutoEyesClient.java` | Client entry point; loads configuration, creates the session, and registers local eye use, client ticks and commands. |
| `EyeSession.java` | Records the player's recent positions, tracks nearby eye entities, collects samples, keeps only rays that start at the player, rejects unreliable throws, maintains measurements, invokes the solver, suggests movement, and handles reset, undo, and arrival. |
| `EyeTracker.java` | Collects distinct samples through the full eye flight independently of Minecraft, remembers up to 1024 recently handled eyes, and queues completions before callbacks run. |
| `PlayerPath.java` | Validates launch positions within a tick of local use, keeping history through spawn delay and the full observation window. |
| `LineFit.java` | Fits a total-least-squares line through X/Z samples and estimates a bearing error floor from packet resolution, residuals and sample spacing. |
| `EyeThrow.java` | Immutable measured ray, projected launch position and per-flight bearing error floor. |
| `SearchQueue.java` | Serializes background history changes, bounds pending work, and delivers results on the client thread; detaches obsolete work on reset or world replacement. |
| `ThrowHistory.java` | Maintains bounded accepted measurements and checks conflicting throws for a possible change of target. |
| `Confirmation.java` | Tracks which chunk currently qualifies for a final announcement and arrival. |
| `ThrowGuidance.java` | Compares weighted candidate separation on both sides of a throw and returns a destination within the reset distance. |
| `StrongholdRings.java` | Vanilla ring geometry and nearest-structure distance bounds. |
| `StrongholdPrior.java` | Integrated chunk density and biome snapping. |
| `Angles.java` | Bearing conventions, wrapped angle differences, compass headings, and compass labels. |
| `StrongholdSolver.java` | Generates candidate chunks, applies stronghold-ring and biome-snapping priors, scores measured bearings, and normalizes probabilities. |
| `ChatReporter.java` | Builds chat messages, confidence colors, and coordinate components with copy actions. |
| `EyeCommands.java` | Registers the client commands `/eyes reset`, `/eyes undo`, and `/eyes config`, and opens settings safely across 26.1.x and 26.2+ screen APIs. |
| `EyeConfig.java` | Loads, clamps, and saves configuration in Fabric's config directory as `autoeyes.json`. |
| `ClothScreen.java` | Builds the optional Cloth Config settings screen. |
| `EyeModMenu.java` | Connects the optional Mod Menu integration to the settings screen. |

`src/main/resources/fabric.mod.json` defines the client-only environment, entry points, required dependencies, and suggested integrations. Gradle substitutes its `${version}` placeholder during resource processing.

`settings.gradle` configures plugin repositories, the Java toolchain resolver, and the `autoeyes` project name. `gradle/wrapper/` and the root wrapper scripts define the build launcher.

## Runtime flow and constraints

1. On each client tick, `EyeSession` checks the world and dimension. Measurements are cleared on disconnect or whenever the client level instance changes; eye tracking only runs in the Overworld. The player's X/Z is recorded into `PlayerPath` on every Overworld tick.
2. Local eye use is recorded before the tick scan. `EyeTracker` matches recent uses to nearby first sightings one-to-one, choosing the closest pair in the scan first. Use and path clocks advance once per Overworld tick. The 149-position history covers the 20-tick matching window, 128 tracked ticks and a preceding launch tick.
3. Sample distinct X/Z positions from `eye.getPositionCodec().getBase()` through disappearance or 128 ticks. Process completions after tracking iteration. Reject fits with a non-finite `LineFit.minimumError`; sparse but usable flights can have a larger error floor. When the first base exactly equals the captured local use, fit through that full-precision spawn; otherwise fit freely. Reject substantial backtracking and approaching tracks whose first observation lies behind the projected launch. `PlayerPath` requires a position within one tick and 0.5 blocks of the captured use and within 0.35 blocks of the fitted line. Project this position onto the line for the solver origin.
4. `SearchQueue` orders background history changes and delivers results on the client thread. Reset, arrival and level replacement detach the old history. Reset and arrival discard pending samples and uses while retaining recent eye IDs. Keep game state and chat access on the client thread. Pending work is bounded to 64 requests; rejected work is reported to the player and settings retries on a later tick. An exception in a report is routed to failure handling without blocking later work.
5. `ThrowHistory` checks each new throw against accepted measurements. A conflicting throw suspends confirmation pending another observation. Identical observations at the same launch are scored once, and accepted history is capped at 64 throws; a further consistent throw is reported as full and changes nothing. Chat reports the prediction and offers a reset-safe destination when confidence is low. Arrival requires the currently confirmed chunk and no pending calculation; `/eyes reset` and `/eyes undo` are also available.

Preserve these conventions when changing the implementation:

- Math uses X/Z coordinates. Bearings are degrees, with `-atan2(dx, dz)` and south at zero. Chat headings instead use north at zero and east at 90 degrees. Use `Angles` for conversions and wrapped differences.
- The eye targets the chunk corner `(chunkX * 16, chunkZ * 16)`. Displayed Overworld coordinates use `(chunkX * 16 + 4, chunkZ * 16 + 4)`. Keep these calculations distinct, including at negative coordinates.
- Candidate probabilities are normalized across all scored candidates before the displayed list is trimmed to at most three. The displayed probabilities need not sum to one.
- `StrongholdSolver.solve` returns null for empty measurements or absent candidates, and throws `IllegalArgumentException` for non-finite measurement fields or a non-finite/non-positive standard deviation. Bearing error is in degrees.
- Intersect ring rows with every throw's five-sigma cone and nearest-distance disk. Score viable chunks once and normalize over all of them, retaining up to 24 for movement and displaying at most three. Compute nearest distances from the floored player position to local `(8,8)` and bearings to local `(0,0)`. The final nine strongholds occupy ten angular slots, leaving one double gap.
- Keep `Angles`, `EyeThrow`, `LineFit`, `EyeTracker`, and `StrongholdSolver` independent of Minecraft APIs so their behavior can be checked in isolation.
- Anchor each bearing at the launch position selected from `PlayerPath` and projected onto the fitted ray. Keep the unprojected launch position for nearest-structure distances, resets and movement guidance. `LineFit`'s centroid is only a fit statistic.
- Keep expensive candidate scoring tied to measurement changes rather than running it on every client tick.
- Fabric API is required. Mod Menu and Cloth Config are optional and declared `compileOnly`; preserve guards around optional functionality. Do not make the main client entry point require optional classes.
- Configuration defaults and bounds are defined in `EyeConfig` and reused by `ClothScreen`. Defaults are 90% confidence, a 1000-block reset distance, and 0.01 degrees of bearing error. Preserve saved values in range. Non-finite bearing errors revert to the default before use or serialization. The effective error is at least the per-flight floor.
- Keep player-facing chat construction in `ChatReporter`, including confidence styling and clickable coordinates.
- Open command-requested settings after chat submission finishes, using the end-of-client-tick callback. Opening a screen synchronously inside a chat command lets Minecraft immediately close it.
- Treat confidence as an approximate model result: biome snapping and nearest-target probabilities are estimates, and candidate corridors truncate likelihood tails. Do not claim numerical equivalence to Ninjabrain Bot or calibrated multiplayer confidence without independent evidence. Version-specific sources and limitations are recorded in `docs/verification.md`.

## Build and validation

Run commands from the project root using the included wrapper:

| Purpose | Windows PowerShell | macOS/Linux |
| --- | --- | --- |
| Compile and package, including configured checks | `.\gradlew.bat build` | `./gradlew build` |
| Run regression tests | `.\gradlew.bat test` | `./gradlew test` |
| Launch a development client | `.\gradlew.bat runClient` | `./gradlew runClient` |

Java 25 is required by the toolchain and compiler release settings. `settings.gradle` configures toolchain provisioning. The first build may need network access for Gradle, the toolchain, and dependencies. Build artifacts are written under `build/`, with jars named `autoeyes-<mod_version>-mc<minecraft_version>.jar` in `build/libs/`. The manifest metadata is expanded for the selected Minecraft version and optional dependency versions, so pass overrides with `-Pminecraft_version=... -Pfabric_api_version=... -Pmodmenu_version=... -Pcloth_config_version=...` when building another supported version.

`.github/workflows/build.yml` builds and tests Minecraft 26.1.2, 26.2, 26.3, 26.4, and 26.4.1 on pushes, pull requests, and manual runs, uploading one jar per version. Pushing a `v*` tag publishes all five jars as a GitHub release after every matrix build passes.

JUnit Jupiter regression tests live in `src/test/java/com/autoeyes/`; their version is set by `junit_version` in `gradle.properties`. They cover numerical edge cases, solver results, configuration sanitization, eye tracking, and measurements simulated with Minecraft's actual movement and packet codecs. `MinecraftMechanicsTest` bootstraps the game and reflects its private eye movement helper, so a game update may require adapting that check. A successful build runs these tests and verifies packaging; it does not verify in-game integration.

- For source, resource, or build changes, run the relevant Gradle checks and report the actual outcome or blocker.
- For numerical changes, check representative rays, angle wrapping, negative coordinates, degenerate fits, and candidate ranking/probabilities as applicable. Add focused regression tests for substantive behavior changes when useful; do not add tests that merely repeat the implementation. Eye tracking changes should verify the full simulated Minecraft flight and completion on entity disappearance.
- For session, command, chat, or settings changes, manually check the affected behavior in a Fabric client when available. Useful scenarios include a first throw, multiple throws, rejected samples, reset, undo, dimension changes, arrival, and settings persistence.
- Optional-integration changes should be checked with the relevant mods present and absent. The current `compileOnly` declarations do not install those integrations in the development runtime automatically.
- For documentation-only changes, verify accuracy, referenced paths, and changelog coverage. A game build is not required solely for Markdown edits.

## Editing practices

- Follow the existing Java style: tabs for indentation, braces on the same line, descriptive names, and grouped imports. No formatter or lint configuration is currently defined.
- Keep changes focused on the requested task and preserve unfamiliar user edits. Inspect the current files before editing; this workspace may not be a Git checkout.
- Keep dependency versions centralized in `gradle.properties`. Coordinate compatibility changes with `fabric.mod.json` and the Java toolchain where necessary.
- Edit source files, not generated copies. Treat `build/`, `.gradle/`, and `.freebuff/` as generated output, caches, or tool metadata rather than application source.
- Update this guide when architecture, commands, build requirements, or validation practices change, and record that update in `changelog.md` with model attribution.
