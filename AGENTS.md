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

The current build targets Minecraft 26.2 and Java 25. Dependency versions and the mod version live in `gradle.properties`. `build.gradle` uses Fabric Loom's non-remapping plugin because Minecraft 26.1+ is unobfuscated; do not introduce an older Yarn/remapping setup by assumption. The wrapper selects Gradle 9.8.2.

## Source map

All Java source is in `src/main/java/com/autoeyes/`.

| File | Responsibility |
| --- | --- |
| `AutoEyesClient.java` | Client entry point; loads configuration, creates the session, and registers the end-of-client-tick callback and commands. |
| `EyeSession.java` | Records the player's recent positions, tracks nearby eye entities, collects samples, keeps only rays that start at the player, rejects unreliable throws, maintains measurements, invokes the solver, suggests movement, and handles reset, undo, and arrival. |
| `EyeTracker.java` | Collects distinct samples through the full eye flight independently of Minecraft, remembers up to 1024 recently handled eyes, and queues completions before callbacks run. |
| `PlayerPath.java` | Holds enough player X/Z positions to cover the eye tracker's bounded observation window and preceding launch tick, validates fitted ray origins, and estimates the launch position from the player's first-seen position. |
| `LineFit.java` | Fits a total-least-squares line through X/Z samples and returns its bearing, baseline, and residual error. |
| `EyeThrow.java` | Immutable measured ray anchored at the estimated launch position, which also serves as the player position for reset and movement guidance. |
| `Angles.java` | Bearing conventions, wrapped angle differences, compass headings, and compass labels. |
| `StrongholdSolver.java` | Generates candidate chunks, applies stronghold-ring and biome-snapping priors, scores measured bearings, and normalizes probabilities. |
| `ChatReporter.java` | Builds chat messages, confidence colors, and coordinate components with copy actions. |
| `EyeCommands.java` | Registers the client commands `/eyes reset`, `/eyes undo`, and `/eyes config`. |
| `EyeConfig.java` | Loads, clamps, and saves configuration in Fabric's config directory as `autoeyes.json`. |
| `ClothScreen.java` | Builds the optional Cloth Config settings screen. |
| `EyeModMenu.java` | Connects the optional Mod Menu integration to the settings screen. |

`src/main/resources/fabric.mod.json` defines the client-only environment, entry points, required dependencies, and suggested integrations. Gradle substitutes its `${version}` placeholder during resource processing.

`settings.gradle` configures plugin repositories, the Java toolchain resolver, and the `autoeyes` project name. `gradle/wrapper/` and the root wrapper scripts define the build launcher.

## Runtime flow and constraints

1. On each client tick, `EyeSession` checks the world and dimension. Measurements are cleared on disconnect or whenever the client level instance changes; eye tracking only runs in the Overworld. The player's X/Z is recorded into `PlayerPath` on every Overworld tick.
2. Nearby `EyeOfEnder` entities are sampled in X/Z by `EyeTracker` until they disappear or have been tracked for 128 ticks. Completions are reported after tracking iteration, and the fit uses the full observed flight instead of stopping at an early baseline threshold. This bounds retention and ensures the player-path history covers every tracked tick even when a modified server keeps an eye alive longer than vanilla's roughly 80-tick lifetime.
3. A fitted ray is accepted only when `PlayerPath` finds a position it passes within 0.35 blocks of during the tracked eye flight. Its bounded history retains 129 positions: the 128-tick observation window plus one preceding launch tick, so the launch position remains available when the longest tracked flight completes. Among matching positions, the one nearest the player's position when tracking began estimates the launch position, which is projected onto the fitted ray so the solver origin agrees with the measured bearing. An eye entity carries no thrower identity, so this geometric test replaces proximity: a foreign ray that close points the same way and carries the same bearing.
4. Accepted fits become `EyeThrow` measurements anchored at that estimated launch position, so candidate bearings are evaluated from the player's throw location instead of the fitted line's midpoint. Reset and arrival discard pending samples and retain eye IDs in the bounded recent cache so an eye that briefly leaves and returns is not immediately measured twice.
5. The solver ranks stronghold chunks using all retained throws. Chat reports candidates, confidence, and movement suggestions. Reaching the predicted chunk clears the measurements; reset and undo are also available as commands.

Preserve these conventions when changing the implementation:

- Math uses X/Z coordinates. Bearings are degrees, with `-atan2(dx, dz)` and south at zero. Chat headings instead use north at zero and east at 90 degrees. Use `Angles` for conversions and wrapped differences.
- The eye targets the chunk corner `(chunkX * 16, chunkZ * 16)`. Displayed Overworld coordinates use `(chunkX * 16 + 4, chunkZ * 16 + 4)`. Keep these calculations distinct, including at negative coordinates.
- Candidate probabilities are normalized across all scored candidates before the displayed list is trimmed to at most three. The displayed probabilities need not sum to one.
- `StrongholdSolver.solve` returns null for empty measurements or absent candidates, and throws `IllegalArgumentException` for non-finite measurement fields or a non-finite/non-positive standard deviation. Bearing error is in degrees.
- Candidate generation clips ray walks to the stronghold region rather than capping distance from the player. It skips repeated chunk neighborhoods; scoring selects the top three without sorting all candidates, while still normalizing over all of them.
- Keep `Angles`, `EyeThrow`, `LineFit`, `EyeTracker`, and `StrongholdSolver` independent of Minecraft APIs so their behavior can be checked in isolation.
- Anchor each solver measurement at the estimated launch position selected from `PlayerPath` and projected onto the fitted ray; `LineFit`'s centroid is only a fit statistic and is not the eye's ray origin.
- Keep expensive candidate scoring tied to measurement changes rather than running it on every client tick.
- Fabric API is required. Mod Menu and Cloth Config are optional and declared `compileOnly`; preserve guards around optional functionality. Do not make the main client entry point require optional classes.
- Configuration defaults and bounds are defined in `EyeConfig` and reused by `ClothScreen`. Defaults are 90% confidence, a 1000-block reset distance, and 0.05 degrees of bearing error. Non-finite bearing errors revert to the default before use or serialization.
- Keep player-facing chat construction in `ChatReporter`, including confidence styling and clickable coordinates.
- Open command-requested settings after chat submission finishes, using the end-of-client-tick callback. Opening a screen synchronously inside a chat command lets Minecraft immediately close it.
- Treat confidence as an approximate model result: the prior samples chunk densities and candidate corridors truncate likelihood tails. Do not claim numerical equivalence to Ninjabrain Bot or calibrated multiplayer confidence without independent evidence. Version-specific sources and limitations are recorded in `docs/verification.md`.

## Build and validation

Run commands from the project root using the included wrapper:

| Purpose | Windows PowerShell | macOS/Linux |
| --- | --- | --- |
| Compile and package, including configured checks | `.\gradlew.bat build` | `./gradlew build` |
| Run regression tests | `.\gradlew.bat test` | `./gradlew test` |
| Launch a development client | `.\gradlew.bat runClient` | `./gradlew runClient` |

Java 25 is required by the toolchain and compiler release settings. `settings.gradle` configures toolchain provisioning. The first build may need network access for Gradle, the toolchain, and dependencies. Build artifacts are written under `build/`, with jars in `build/libs/`.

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
