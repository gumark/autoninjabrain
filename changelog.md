# Changelog

All notable changes to this project are documented in this file.

The format is based on [Keep a Changelog 1.1.0](https://keepachangelog.com/en/1.1.0/), with each entry additionally recording the model that made the change and the validation that was run.

Changes are grouped under the Keep a Changelog change type that best matches their dominant effect and ordered newest first within each type. Version headings are added when a release is published; comparison link references are omitted.

## [Unreleased]

### Removed

- **2026-12-29 - Remove the unsupported-dimension chat warning.**
  - `src/main/java/com/autoeyes/EyeSession.java`: Removed the per-dimension warning state and chat notice so entering any non-Overworld dimension now silently clears state and suspends tracking.
  - `src/main/java/com/autoeyes/ChatReporter.java`: Removed the now-unused `otherDimension` message builder.
  - `changelog.md`: Recorded this task and its model attribution.
  - Model: DeepSeek 4.1 Flash 1214 (`salgrouter/deepseek-4.1-flash-1214`).
  - Validation: `.\gradlew.bat build --console=plain` passed, compiling the mod, running all 124 JUnit tests across 14 suites with zero failures or skips, and packaging the jar. No interactive Fabric client check was run because no live game session was available.

### Fixed

- **2026-12-29 - Harden eye measurement, solver stability and bounded search lifecycle.**
  - `src/main/java/com/autoeyes/LineFit.java`: Anchor total least squares at the exact spawn only when the first observed base equals the captured local use, otherwise fit freely; use numerically shifted sums, reject reversal beyond 0.5 blocks, reject malformed/null samples, and remove the unnecessary lever-fraction rejection. Model: GPT-6.3 Astra (ChatFlows) (`chatflows/gpt-6.3-astra`).
  - `src/main/java/com/autoeyes/EyeSession.java`: Use the launch-aware fit, reject approaching tracks whose first observation lies behind the launch, remove the duplicate error-limit check, guard stale settings reports, bound history/queue failure reporting, and distinguish search failure from "no candidates". Model: GPT-6.3 Astra (ChatFlows) (`chatflows/gpt-6.3-astra`).
  - `src/main/java/com/autoeyes/ChatReporter.java`: Add explicit search-failure, busy-queue and full-history messages so rejected work is visible to the player. Model: GPT-6.3 Astra (ChatFlows) (`chatflows/gpt-6.3-astra`).
  - `src/main/java/com/autoeyes/EyeTracker.java`: Share the Euclidean sample-separation rule with `LineFit` and remove the unused player-position arguments from `observe`. Model: GPT-6.3 Astra (ChatFlows) (`chatflows/gpt-6.3-astra`).
  - `src/main/java/com/autoeyes/SearchQueue.java`: Bound pending operations to 64, decrement on delivery, catch report exceptions, and keep later work alive after failures. Model: GPT-6.3 Astra (ChatFlows) (`chatflows/gpt-6.3-astra`).
  - `src/main/java/com/autoeyes/ThrowHistory.java`: Cap accepted history at 64 with a FULL outcome, preserve the prior result and pending-anomaly handling, and prevent silent eviction of undoable constraints. Model: GPT-6.3 Astra (ChatFlows) (`chatflows/gpt-6.3-astra`); pending-anomaly correction by DeepSeek V4.1 Flash 1214 (TurboRoute) (`turboroute/deepseek-v4.1-flash-1214`).
  - `src/main/java/com/autoeyes/StrongholdSolver.java`: Normalize bearings before cone checks, deduplicate equivalent rays so repeated packets do not multiply likelihood evidence, and ignore zero-length candidate rays. Model: GPT-6.3 Astra (ChatFlows) (`chatflows/gpt-6.3-astra`).
  - `src/main/java/com/autoeyes/StrongholdPrior.java`: Replace cancellation-prone disk-overlap subtraction with a factored chord-and-angle formula and expose it for numerical testing. Model: GPT-6.3 Astra (ChatFlows) (`chatflows/gpt-6.3-astra`); testability adjustment by DeepSeek V4.1 Flash 1214 (TurboRoute) (`turboroute/deepseek-v4.1-flash-1214`).
  - `src/main/java/com/autoeyes/ThrowGuidance.java`: Use each flight's effective error floor when choosing the meaningful candidate separation. Model: GPT-6.3 Astra (ChatFlows) (`chatflows/gpt-6.3-astra`).
  - `src/main/java/com/autoeyes/Angles.java`: Avoid premature addition before modulo when converting headings and retain wrapped differences for large inputs. Model: GPT-6.3 Astra (ChatFlows) (`chatflows/gpt-6.3-astra`).
  - `src/test/java/com/autoeyes/MinecraftMechanicsTest.java`: Update the simulated flight to observe through the simplified tracker API and fit with the captured launch. Model: GPT-6.3 Astra (ChatFlows) (`chatflows/gpt-6.3-astra`).
  - `src/test/java/com/autoeyes/EyeTrackerTest.java`: Update observer calls and add a diagonal Euclidean-spacing regression. Model: GPT-6.3 Astra (ChatFlows) (`chatflows/gpt-6.3-astra`); test extension by DeepSeek V4.1 Flash 1214 (TurboRoute) (`turboroute/deepseek-v4.1-flash-1214`).
  - `src/test/java/com/autoeyes/PlayerPathTest.java`: Update observer calls and add a regression for an approaching eye that lies on the infinite line but behind its launch. Model: GPT-6.3 Astra (ChatFlows) (`chatflows/gpt-6.3-astra`); test extension by DeepSeek V4.1 Flash 1214 (TurboRoute) (`turboroute/deepseek-v4.1-flash-1214`).
  - `src/test/java/com/autoeyes/LineFitTest.java`: Cover exact-spawn short-flight anchoring, vanilla-like overshoot versus reversal, and malformed sample handling. Model: DeepSeek V4.1 Flash 1214 (TurboRoute) (`turboroute/deepseek-v4.1-flash-1214`).
  - `src/test/java/com/autoeyes/StrongholdPriorTest.java`: Compare large-offset lens area with an independent Simpson reference and check containment and tangency. Model: DeepSeek V4.1 Flash 1214 (TurboRoute) (`turboroute/deepseek-v4.1-flash-1214`).
  - `src/test/java/com/autoeyes/StrongholdSolverTest.java`: Check that identical rays are scored once and that a zero-length ray cannot score its own chunk. Model: DeepSeek V4.1 Flash 1214 (TurboRoute) (`turboroute/deepseek-v4.1-flash-1214`).
  - `src/test/java/com/autoeyes/ThrowGuidanceTest.java`: Check that a flight's effective error floor widens movement-guidance separation. Model: DeepSeek V4.1 Flash 1214 (TurboRoute) (`turboroute/deepseek-v4.1-flash-1214`).
  - `src/test/java/com/autoeyes/AnglesTest.java`: Check wrapped heading periodicity around the full circle. Model: DeepSeek V4.1 Flash 1214 (TurboRoute) (`turboroute/deepseek-v4.1-flash-1214`).
  - `src/test/java/com/autoeyes/SearchQueueTest.java`: Cover queue saturation, rejection, recovery, and report-exception delivery. Model: DeepSeek V4.1 Flash 1214 (TurboRoute) (`turboroute/deepseek-v4.1-flash-1214`).
  - `src/test/java/com/autoeyes/ThrowHistoryTest.java`: Cover capacity rejection, undo after capacity, and clearing a pending anomaly by a consistent throw at capacity. Model: DeepSeek V4.1 Flash 1214 (TurboRoute) (`turboroute/deepseek-v4.1-flash-1214`).
  - `docs/verification.md` and `AGENTS.md`: Document launch-constrained fitting, reversal filtering, ray deduplication, stable overlap math, bounded history/queue behavior, and the remaining accuracy assumptions. Model: DeepSeek V4.1 Flash 1214 (TurboRoute) (`turboroute/deepseek-v4.1-flash-1214`).
  - `changelog.md`: Recorded the audit changes, mixed-model per-file attribution, validation, and omitted live checks. Model: DeepSeek V4.1 Flash 1214 (TurboRoute) (`turboroute/deepseek-v4.1-flash-1214`).
  - Model: GPT-6.3 Astra (ChatFlows) (`chatflows/gpt-6.3-astra`); DeepSeek V4.1 Flash 1214 (TurboRoute) (`turboroute/deepseek-v4.1-flash-1214`).
  - Validation: `.\gradlew.bat test --console=plain` passed all 137 JUnit tests across 14 suites with zero failures or skips; `.\gradlew.bat build --console=plain` completed successfully and packaged the Minecraft 26.2 jar. The deterministic `MinecraftMechanicsTest` exercises the cached game's movement, velocity and packet codecs. No interactive `runClient` session was run because no live game session was available; optional integrations and live multiplayer confidence were not manually verified.

## [1.0.0] - 2026-12-24

### Added

- **2026-12-24 - Add multi-version GitHub Actions builds and prepare the 1.0.0 release.**
  - `.github/workflows/build.yml`: Added a matrix workflow that builds and tests Minecraft 26.1.2, 26.2, 26.3, 26.4, and 26.4.1 with compatible Fabric API, Mod Menu, and Cloth Config versions, uploads each jar, and publishes all five jars to a GitHub release when a `v*` tag is pushed.
  - `build.gradle`: Expand Minecraft and optional dependency versions into `fabric.mod.json` and include the Minecraft version in jar names so each release artifact is distinct.
  - `gradle.properties`: Set the independent mod version to `1.0.0`, pin Loom to `1.19.7`, and update the default 26.2 dependency versions to match CI.
  - `src/main/resources/fabric.mod.json`: Use expanded Minecraft and optional dependency version constraints for each build.
  - `src/main/java/com/autoeyes/EyeCommands.java`: Resolve the current screen through `Gui.screen()` on 26.2+ and the `Minecraft.screen` field on 26.1.x so the same source builds across all five supported versions.
  - `AGENTS.md`: Document the multi-version build properties, artifact naming, workflow matrix, and tag-triggered release process.
  - `changelog.md`: Promoted the accumulated changes to the `1.0.0` release section and recorded this task with model attribution and validation.
  - Model: GPT-6.3 Astra (ChatFlows) (`chatflows/gpt-6.3-astra`).
  - Validation: Ran `.\gradlew.bat build --rerun-tasks --console=plain` for all five matrix entries with their pinned dependency versions; every build passed, and the JUnit report contained 124 tests across 14 suites with zero failures or skips. Verified each jar's embedded `fabric.mod.json` version, Minecraft dependency, and optional dependency suggestions. `git diff --check` passed. GitHub Actions execution and the published release assets were not yet checked at commit time.

- **2026-12-18 - Add a project .gitignore and publish the repository.**
  - `.gitignore`: Ignored Gradle and build output, the development runtime and logs, IDE metadata, local tool metadata, and operating system files so only project sources, configuration, wrapper files, and documentation are tracked.
  - `changelog.md`: Recorded this task and its model attribution.
  - Model: DeepSeek V4.1 Flash (`agentrouter/deepseek-v4.1-flash`).
  - Validation: Checked the tracked file list before committing to confirm generated directories were excluded while sources, Gradle wrapper files, documentation, and configuration were included; pushed the initial commit to `https://github.com/gumark/autoninjabrain`. A game build was not run because only `.gitignore` and changelog documentation changed.

- **2026-12-15 - Add boat-assisted eye measurements.**
  - `src/main/java/com/autoeyes/BoatAngle.java`: Added reset-yaw snapping and Minecraft mouse-sensitivity step reconstruction for boat-assisted bearings.
  - `src/main/java/com/autoeyes/EyeCommands.java`: Registered `/boateye` for the arm-then-measure workflow after dismounting.
  - `src/main/java/com/autoeyes/EyeSession.java`: Captured boat reset yaw and sensitivity, measured the aimed eye with its reconstructed bearing, and replaced only a matching automatic measurement by entity UUID.
  - `src/main/java/com/autoeyes/EyeThrow.java`: Added per-measurement bearing error, boat marker, and eye UUID so solver weighting and duplicate suppression follow the measured entity.
  - `src/main/java/com/autoeyes/EyeTracker.java`: Retained eye identity through tracking completions and allowed manual measurement to suppress the matching automatic completion.
  - `src/main/java/com/autoeyes/StrongholdSolver.java`: Applied each throw's configured bearing error when generating corridors and scoring candidates.
  - `src/main/java/com/autoeyes/EyeConfig.java`: Added the boat bearing error setting with a `0.01` degree default and `0.001..0.1` degree bounds.
  - `src/main/java/com/autoeyes/ClothScreen.java`: Added the boat bearing error control to the optional settings screen.
  - `src/main/java/com/autoeyes/ChatReporter.java`: Explained the tall-resolution aiming requirement in the armed workflow message.
  - `src/test/java/com/autoeyes/BoatAngleTest.java`: Covered reset snapping, mouse-step reconstruction across the yaw boundary, and invalid inputs.
  - `src/test/java/com/autoeyes/EyeConfigTest.java`: Covered the boat error default, finite bounds, and non-finite fallback.
  - `src/test/java/com/autoeyes/EyeSessionIdentityTest.java`: Verified UUID matching removes the same eye while preserving a nearby, similarly angled distinct eye.
  - `src/test/java/com/autoeyes/EyeTrackerTest.java`: Verified tracking completions retain the eye UUID.
  - `src/test/java/com/autoeyes/StrongholdSolverTest.java`: Verified a boat measurement uses its per-throw bearing error.
  - `docs/verification.md`: Documented the command sequence, aiming precision limits, identity behavior, boat setting, and remaining in-game checks against the Ninjabrain Bot guide.
  - `AGENTS.md`: Documented the `/boateye` workflow, eye identity, configuration default, and validation expectations.
  - `changelog.md`: Recorded this task, changed files, model attribution, and validation.
  - Model: GPT-6 Astra (`jarvis/gpt-6-astra`).
  - Validation: The first build run exposed an unsuitable solver-test fixture; after adjusting it, `./gradlew test --tests com.autoeyes.StrongholdSolverTest.boatMeasurementUsesItsOwnBearingError --console=plain` passed and `./gradlew build --console=plain` passed with 36 tests and packaging. Reviewed the workflow against the Ninjabrain Bot boat guide and checked documentation paths and changelog file coverage. An interactive Fabric client check was not run because no game session was available.

- **2026-12-13 - Add project guidance and model-attributed change history.**
  - `AGENTS.md`: Added a guide based on analysis of all 11 Java source files, Fabric metadata, and Gradle configuration. Documented architecture, runtime flow, numerical conventions, optional integrations, build commands, validation, and editing practices. Required every future change to be recorded in this changelog with the responsible model and validation results.
  - `changelog.md`: Created the change history and recorded this documentation task, including model attribution for both added files.
  - Model: GPT-6.1 Sol (`xingchi/gpt-6.1-sol`).
  - Validation: Compared the guide against the source and build configuration; checked documented project paths, source-file coverage, model attribution, and the required change-history policy. Gradle build and in-game checks were not run because only Markdown documentation changed.

### Changed

- **2026-12-23 - Preserve all valid candidates in solver corridors.**
  - `src/main/java/com/autoeyes/StrongholdSolver.java`: Widened one-ray candidate corridors to the same five-sigma bound used by fit validation and removed the fixed 24-chunk span cap, preventing plausible noisy or distant targets from being excluded before scoring.
  - `changelog.md`: Recorded this task and its model attribution.
  - Model: GPT-6.3 Astra (`chatflows/gpt-6.3-astra`).
  - Validation: `.gradlew.bat test --console=plain` and `.gradlew.bat build --console=plain` passed. No interactive Fabric client check was run because no live game session was available.

- **2026-12-21 - Fit each eye's full observed flight before reporting its bearing.**
  - `src/main/java/com/autoeyes/EyeTracker.java`: Continue sampling after the former eight-block threshold and complete only when the eye disappears, using a 128-sample cap for modified lifetimes.
  - `src/test/java/com/autoeyes/EyeTrackerTest.java`: Verify that a long flight is retained in full, completes on disappearance, and is bounded for modified lifetimes.
  - `src/test/java/com/autoeyes/MinecraftMechanicsTest.java`: Exercise line fitting and solving with the full simulated 80-tick vanilla eye flight.
  - `src/test/java/com/autoeyes/PlayerPathTest.java`: Verify launch estimation chooses the valid recorded position closest to the first-seen player position.
  - `AGENTS.md` and `docs/verification.md`: Document full-flight sampling, the report delay, sample cap, and validation expectation.
  - `changelog.md`: Recorded this task and its model attribution.
  - Model: GPT-6 Astra (`jarvis/gpt-6-astra`).
  - Validation: The initial test run exposed two tests still expecting early eight-block completion; updated them for disappearance-based completion. A follow-up compile found NUL bytes appended to `EyeTrackerTest.java`, which were removed. Final `./gradlew.bat test --console=plain` and `./gradlew.bat build --console=plain` passed. No interactive client check was run because no live game session was available.

- **2026-12-20 - Anchor each measured bearing at the estimated launch position.**
  - `src/main/java/com/autoeyes/PlayerPath.java`: Select the recorded player position on the fitted ray that is closest to the player's first-seen position, providing a launch estimate for the measurement.
  - `src/main/java/com/autoeyes/EyeSession.java`: Use the selected launch position as the eye ray origin and player throw position, so solver bearings and distance resets use the same position.
  - `src/main/java/com/autoeyes/EyeThrow.java`: Clarify that the stored X/Z position is the estimated launch position.
  - `AGENTS.md` and `docs/verification.md`: Document the launch-origin selection, its solver use, and remaining timing error.
  - `changelog.md`: Recorded this task and its model attribution.
  - Model: GPT-6 Astra (`jarvis/gpt-6-astra`).
  - Validation: `.\gradlew.bat compileJava --console=plain` passed. Regression tests and interactive-client checks were not run; no test run was requested, and no live game session is available.

- **2026-12-16 - Measure each eye over a longer baseline and only accept rays that start at the player.**
  - `src/main/java/com/autoeyes/EyeTracker.java`: Raised the completion baseline from 3 to 8 blocks so a measurement fits most of the eye's short flight instead of its first few ticks; an eye that never covers eight blocks (a stronghold closer than that) still completes when it disappears.
  - `src/main/java/com/autoeyes/PlayerPath.java`: Added a bounded 110-tick history of the player's X/Z positions and a `startedHere` test that accepts a fitted ray only when it passes within 0.35 blocks of one of them. The test covers the whole eye lifetime and is cleared with the tracker.
  - `src/main/java/com/autoeyes/EyeSession.java`: Records the player's position every Overworld tick and replaces the 16-block first-sight and 2-block ray checks with the ray-origin test. `LineFit` and the solver are unchanged.
  - `src/test/java/com/autoeyes/EyeTrackerTest.java`: Updated the completion expectations to the eight-block baseline and strengthened the reappearance check so the eye keeps flying past the threshold before it must stay suppressed.
  - `src/test/java/com/autoeyes/PlayerPathTest.java`: Added coverage for a ray through a recorded position, a ray beside the path, movement along the path, eviction after an eye flight, and clearing.
  - `AGENTS.md`: Documented `PlayerPath`, the eight-block baseline, and the geometric attribution rule in the source map and runtime flow.
  - `docs/verification.md`: Documented the straight-ray geometry, the 0.35-block origin test, its limits, and the roughly one-second reporting delay.
  - `changelog.md`: Recorded this task and its model attribution.
  - Model: DeepSeek V4.1 Flash (`agentrouter/deepseek-v4.1-flash`).
  - Validation: `.\gradlew.bat build --console=plain` passed; JUnit XML reports 35 tests across 7 suites with zero failures, errors, or skips, including the four vanilla-trajectory mechanics checks. `build/libs/autoeyes-26.2.jar` contains `PlayerPath` and still no `BoatEye`. No interactive Fabric client was available, so the longer measurement delay and the attribution threshold were not observed in game.

- **2026-12-16 - Make `/boateye` place, board, throw, and measure by itself.**
  - `src/main/java/com/autoeyes/BoatEye.java`: Added the automatic sequence. It finds a boat and an eye of ender in the hotbar, tries a set of pitches until the boat item's ray lands on nearby ground or water, sends that aim with the use packet, restores the player's view and syncs the restored rotation, waits for the spawned boat, boards it, and throws the eye. It reports a missing item, cramped ground, a missing boat entity, or a failed mount, and it resets on world changes.
  - `src/main/java/com/autoeyes/EyeSession.java`: Removed the manual arm/aim state, boat reset capture, view-ray eye picking, and eye-UUID replacement. `/boateye` now delegates to `BoatEye`, and the next completed measurement within a short window is marked boat-assisted.
  - `src/main/java/com/autoeyes/ChatReporter.java`: Replaced the arm, aim, reset, and sensitivity messages with placement, throw, and failure messages for the automatic sequence.
  - `src/main/java/com/autoeyes/EyeThrow.java`: Dropped the per-throw bearing error and eye UUID, which the removed manual measurement was the only user of; kept the boat-assistance marker for chat wording.
  - `src/main/java/com/autoeyes/StrongholdSolver.java`: Scores and validates every measurement with the single supplied bearing error now that no throw carries its own.
  - `src/main/java/com/autoeyes/EyeConfig.java` and `src/main/java/com/autoeyes/ClothScreen.java`: Removed the boat bearing error field, bounds, and control. Old `autoeyes.json` files still load because Gson ignores the unknown key.
  - `src/main/java/com/autoeyes/EyeTracker.java`: Removed the `ignore` primitive, which only the manual measurement used; reset and completion still remember identities.
  - `src/main/java/com/autoeyes/BoatAngle.java`, `src/test/java/com/autoeyes/BoatAngleTest.java`, and `src/test/java/com/autoeyes/EyeSessionIdentityTest.java`: Deleted the reset-yaw reconstruction and the manual-measurement replacement tests with the feature they supported.
  - `src/test/java/com/autoeyes/EyeTrackerTest.java`: Remembers finished identities through a reset instead of the removed `ignore` method, keeping the 1,024-entry cache check.
  - `src/test/java/com/autoeyes/EyeConfigTest.java`: Dropped the boat error cases and added a check that a leftover `boatStandardDeviation` key is ignored.
  - `src/test/java/com/autoeyes/StrongholdSolverTest.java`: Removed the per-throw boat error test that no longer has a matching solver behavior.
  - `docs/verification.md`: Replaced the manual boat description with the automatic sequence and recorded the 26.2 placement, use-packet rotation, interaction-range, client-prediction, and chest-boat findings from `javap`.
  - `AGENTS.md`: Documented the `BoatEye` source, the new `/boateye` flow, the removed boat setting, and the boat-sequence validation expectations.
  - `changelog.md`: Recorded this task and its model attribution.
  - Model: DeepSeek V4.1 Flash (`agentrouter/deepseek-v4.1-flash`).
  - Validation: `.\gradlew.bat build --console=plain` passed; JUnit XML reports 31 tests with zero failures or errors, and the packaged `build/libs/autoeyes-26.2.jar` contains `BoatEye` and no `BoatAngle`. Inspected the 26.2 jar with `javap -c -p`: `BoatItem.use` raycasts with `getPlayerPOVHitResult` and returns success on the client without spawning, `EnderEyeItem.use` also returns success on the client without spawning, `ServerboundUseItemPacket` carries yaw/pitch that `ServerGamePacketListenerImpl.handleUseItem` snaps to before running the item, `MultiPlayerGameMode.interact` sends the boat ID and runs the ride locally, `handleInteract` ignores unknown entity IDs and allows the 1.25 to 2.5 block gap, and `AbstractBoat.setInitialPos` places the boat box above the hit block. An interactive Fabric client was not available, so placement, entity spawning, boarding, and the throw were not exercised in game.

- **2026-12-15 - Adopt Keep a Changelog format and require per-change model attribution.**
  - `AGENTS.md`: Replaced the ad-hoc dated-entry format with Keep a Changelog rules, added a dedicated model-attribution section, and documented the required bullet format.
  - `changelog.md`: Converted the existing history to Keep a Changelog 1.1.0 structure (`Unreleased` plus `Added`/`Changed`/`Fixed` headings with nested file, model, and validation details) without dropping any recorded attribution or validation result; recorded this task.
  - Model: DeepSeek V4.1 Flash (`agentrouter/deepseek-v4.1-flash`).
  - Validation: Documentation-only change; inspected the resulting headings and confirmed every bullet retains a model line and validation note. Gradle build was not run because no source, resource, or build files changed.

- **2026-12-15 - Set mod version to 26.2.**
  - `gradle.properties`: Changed `mod_version` from `1.0.0` to `26.2` so the mod version matches the Minecraft version.
  - Model: DeepSeek V4.1 Flash Fast (`Freebuff`, exact provider/model ID unavailable).
  - Validation: `./gradlew build --console=plain` passed and produced `build/libs/autoeyes-26.2.jar`; no interactive Minecraft client was opened.

- **2026-12-14 - Remove generated-code slop.**
  - `src/main/java/com/autoeyes/LineFit.java`: Dropped the null/array-length guard on samples, which the tracker never produces, and the redundant finite check on the already finite sums. Kept the finite-sample and non-finite-fit guards that the tests rely on.
  - `src/main/java/com/autoeyes/EyeSession.java`: Replaced the inverted `!(error <= limit)` test with an explicit NaN check so the intent is readable; added the missing comment on `MAX_START_DISTANCE`. No behavior change.
  - `src/main/java/com/autoeyes/StrongholdSolver.java`: Shortened the class documentation and removed the inline comment that repeated it. No behavior change.
  - Model: Buffy (`Freebuff`, exact provider/model ID unavailable).
  - Validation: `./gradlew build --console=plain` passed; the test task ran and JUnit reports 29 tests with zero failures/errors. No in-game check was run.

### Removed

- **2026-12-16 - Remove `/boateye` and the boat-assisted workflow.**
  - `src/main/java/com/autoeyes/BoatEye.java`: Deleted the tick-driven place, board, and throw sequence.
  - `src/main/java/com/autoeyes/EyeCommands.java`: Removed the `/boateye` registration; `/eyes reset`, `/eyes undo`, and `/eyes config` are unchanged.
  - `src/main/java/com/autoeyes/EyeSession.java`: Removed the sequence field, its tick hook and reset calls, the `boatEye` entry point, and the five-second boat-assist window.
  - `src/main/java/com/autoeyes/EyeThrow.java`: Removed the boat-assistance flag and the constructor overload that carried it.
  - `src/main/java/com/autoeyes/ChatReporter.java`: Removed the nine boat workflow messages and the "boat-measured" wording, so every throw reports "measured".
  - `src/test/java/com/autoeyes/EyeConfigTest.java`: Removed the leftover boat-config-key test along with the setting it covered.
  - `docs/verification.md`: Removed the boat-sequence section and the boat checks from the remaining runtime list.
  - `AGENTS.md`: Removed the `BoatEye` source row, the `/boateye` runtime step, and the boat-sequence validation guidance.
  - `changelog.md`: Recorded this removal and its model attribution.
  - Model: DeepSeek V4.1 Flash (`agentrouter/deepseek-v4.1-flash`).
  - Validation: `.\gradlew.bat build --console=plain` passed; JUnit XML reports 30 tests with zero failures or errors, and `build/libs/autoeyes-26.2.jar` contains no `BoatEye` class. Searched the Java sources, resources, and documentation for remaining boat references; only earlier changelog entries retain them as history. An interactive Fabric client was not available, so manual throwing and the `/eyes` commands were not exercised in game.

### Fixed

- **2026-12-24 - Give the release job repository context for GitHub CLI.**
  - `.github/workflows/build.yml`: Set `GH_REPO` on the release publishing step so `gh release create` and `gh release upload` work after downloading artifacts without a checkout.
  - `changelog.md`: Recorded this release-job fix, model attribution, and validation.
  - Model: GPT-6.3 Astra (ChatFlows) (`chatflows/gpt-6.3-astra`).
  - Validation: The tag run's five matrix builds succeeded and downloaded all five jars, then failed in `gh` with `fatal: not a git repository`; confirmed the workflow YAML still parses with the expected jobs and matrix. The corrected tag run is required to verify release publication.

- **2026-12-23 - Make eye measurements, stronghold searches and confirmation robust to uncertain throws.**
  - `src/main/java/com/autoeyes/AutoEyesClient.java`: Record local Overworld eye uses and let vanilla process them normally. Model: GPT-6.3 Astra (ChatFlows) (`chatflows/gpt-6.3-astra`).
  - `src/main/java/com/autoeyes/EyeTracker.java`: Match each recent local use to one plausible spawn, prefer the nearest in the scan, and clear pending uses on reset. Model: DeepSeek V4.1 Flash (`agentrouter/deepseek-v4.1-flash`) and GPT-6.3 Astra (ChatFlows) (`chatflows/gpt-6.3-astra`).
  - `src/main/java/com/autoeyes/PlayerPath.java`: Preserve the launch through spawn delay and only validate positions near the use in both time and space. Model: DeepSeek V4.1 Flash (`agentrouter/deepseek-v4.1-flash`) and GPT-6.3 Astra (ChatFlows) (`chatflows/gpt-6.3-astra`).
  - `src/test/java/com/autoeyes/EyeTrackerTest.java`: Check use expiry, one-to-one matching, foreign and simultaneous eyes, corrections and resets. Model: DeepSeek V4.1 Flash (`agentrouter/deepseek-v4.1-flash`) and GPT-6.3 Astra (ChatFlows) (`chatflows/gpt-6.3-astra`).
  - `src/test/java/com/autoeyes/PlayerPathTest.java`: Check launch timing, delayed visibility, projection, noisy flights and later crossings. Model: DeepSeek V4.1 Flash (`agentrouter/deepseek-v4.1-flash`) and GPT-6.3 Astra (ChatFlows) (`chatflows/gpt-6.3-astra`).
  - `src/main/java/com/autoeyes/EyeSession.java`: Sample corrected positions, validate and weight flights, coordinate ordered searches and protect arrival from stale results. Model: GPT-6.3 Astra (ChatFlows) (`chatflows/gpt-6.3-astra`).
  - `src/main/java/com/autoeyes/LineFit.java`: Derive a per-flight angular error floor from packet resolution, residuals, baseline and sample spacing so usable partial flights contribute less and unreliable tracks are rejected. Model: DeepSeek V4.1 Flash (`agentrouter/deepseek-v4.1-flash`) and GPT-6.3 Astra (ChatFlows) (`chatflows/gpt-6.3-astra`).
  - `src/test/java/com/autoeyes/LineFitTest.java`: Check full, short, sparse, noisy and malformed samples and invariance under rotation, translation and reversal. Model: DeepSeek V4.1 Flash (`agentrouter/deepseek-v4.1-flash`) and GPT-6.3 Astra (ChatFlows) (`chatflows/gpt-6.3-astra`).
  - `src/test/java/com/autoeyes/MinecraftMechanicsTest.java`: Replay local uses and corrected positions through disappearance, including batched, omitted and dropped updates, partial observations and close targets. Model: DeepSeek V4.1 Flash (`agentrouter/deepseek-v4.1-flash`) and GPT-6.3 Astra (ChatFlows) (`chatflows/gpt-6.3-astra`).
  - `src/main/java/com/autoeyes/EyeThrow.java`: Preserve the measurement-specific minimum error when settings change and distinguish the fitted origin from the player's position for distances. Model: GPT-6.3 Astra (ChatFlows) (`chatflows/gpt-6.3-astra`).
  - `src/main/java/com/autoeyes/StrongholdRings.java`: Account for the final ring's missing slot and share rounding and snapping bounds so valid distant chunks stay in the search. Model: DeepSeek V4.1 Flash (`agentrouter/deepseek-v4.1-flash`) and GPT-6.3 Astra (ChatFlows) (`chatflows/gpt-6.3-astra`).
  - `src/test/java/com/autoeyes/StrongholdRingsTest.java`: Check the 72-degree gap, seed 75, negative coordinates and nearest-center bounds on randomized worlds. Model: DeepSeek V4.1 Flash (`agentrouter/deepseek-v4.1-flash`).
  - `src/main/java/com/autoeyes/StrongholdSolver.java`: Replace unbounded walks with ring rows clipped by each distance disk and bearing cone, apply effective errors and nearest weighting, and normalize before selecting movement and chat candidates. Model: DeepSeek V4.1 Flash (`agentrouter/deepseek-v4.1-flash`) and GPT-6.3 Astra (ChatFlows) (`chatflows/gpt-6.3-astra`).
  - `src/test/java/com/autoeyes/StrongholdSolverTest.java`: Cover distant and off-axis cones, outer geometry, filtered rankings, effective errors and snapped boundary candidates. Model: DeepSeek V4.1 Flash (`agentrouter/deepseek-v4.1-flash`) and GPT-6.3 Astra (ChatFlows) (`chatflows/gpt-6.3-astra`).
  - `src/main/java/com/autoeyes/StrongholdPrior.java`: Integrate density over rounded chunk cells, cache snapped rows and allow for rounding and biome shifts when estimating nearest-target probability. Model: DeepSeek V4.1 Flash (`agentrouter/deepseek-v4.1-flash`) and GPT-6.3 Astra (ChatFlows) (`chatflows/gpt-6.3-astra`).
  - `src/test/java/com/autoeyes/StrongholdPriorTest.java`: Check boundary mass, symmetry, ring totals and nearest weighting at positive and negative coordinates. Model: DeepSeek V4.1 Flash (`agentrouter/deepseek-v4.1-flash`) and GPT-6.3 Astra (ChatFlows) (`chatflows/gpt-6.3-astra`).
  - `src/main/java/com/autoeyes/EyeConfig.java`: Default new configurations to a 0.01-degree error based on simulated full flights. Model: GPT-6.3 Astra (ChatFlows) (`chatflows/gpt-6.3-astra`).
  - `src/main/java/com/autoeyes/ClothScreen.java`: Explain the minimum error and quality adjustment in settings. Model: GPT-6.3 Astra (ChatFlows) (`chatflows/gpt-6.3-astra`).
  - `src/test/java/com/autoeyes/EyeConfigTest.java`: Check defaulting, non-finite fallback and preservation of saved errors. Model: GPT-6.3 Astra (ChatFlows) (`chatflows/gpt-6.3-astra`).
  - `src/main/java/com/autoeyes/ChatReporter.java`: Show precise bearings, conflicting throws, target changes and clickable next-throw destinations relative to the current player. Model: GPT-6.3 Astra (ChatFlows) (`chatflows/gpt-6.3-astra`).
  - `src/main/java/com/autoeyes/SearchQueue.java`: Serialize background calculations with client-thread reports and detach old histories on reset. Model: GPT-6.3 Astra (ChatFlows) (`chatflows/gpt-6.3-astra`).
  - `src/test/java/com/autoeyes/SearchQueueTest.java`: Exercise reset while work is pending, ordered undo and recovery after a failed solve. Model: GPT-6.3 Astra (ChatFlows) (`chatflows/gpt-6.3-astra`).
  - `src/main/java/com/autoeyes/Confirmation.java`: Track the currently confirmed chunk and revoke it when confidence falls. Model: DeepSeek V4.1 Flash (`agentrouter/deepseek-v4.1-flash`).
  - `src/main/java/com/autoeyes/ThrowHistory.java`: Try new measurements provisionally, reject impossible rays, and switch only when two compatible conflicting throws are separated within the search limit. Model: DeepSeek V4.1 Flash (`agentrouter/deepseek-v4.1-flash`) and GPT-6.3 Astra (ChatFlows) (`chatflows/gpt-6.3-astra`).
  - `src/test/java/com/autoeyes/ThrowHistoryTest.java`: Exercise outlier recovery, changed targets, movement limits, settings changes, undo and invalid inputs. Model: DeepSeek V4.1 Flash (`agentrouter/deepseek-v4.1-flash`) and GPT-6.3 Astra (ChatFlows) (`chatflows/gpt-6.3-astra`).
  - `src/test/java/com/autoeyes/ConfirmationTest.java`: Check re-announcement, threshold edits and correct arrival gating. Model: DeepSeek V4.1 Flash (`agentrouter/deepseek-v4.1-flash`).
  - `src/main/java/com/autoeyes/ThrowGuidance.java`: Compare weighted pairwise separation on both sides, stop at 98% of possible credit to limit detours, and check rounded destinations against movement and reset limits. Model: DeepSeek V4.1 Flash (`agentrouter/deepseek-v4.1-flash`) and GPT-6.3 Astra (ChatFlows) (`chatflows/gpt-6.3-astra`).
  - `src/test/java/com/autoeyes/ThrowGuidanceTest.java`: Cover limited movement, weighted direction choice, unreachable splits and diagonal rounding. Model: DeepSeek V4.1 Flash (`agentrouter/deepseek-v4.1-flash`) and GPT-6.3 Astra (ChatFlows) (`chatflows/gpt-6.3-astra`).
  - `src/test/java/com/autoeyes/PredictionPipelineTest.java`: Reproduce confidence loss and undo with actual bearings, and follow the suggested move under the smallest reset setting. Model: GPT-6.3 Astra (ChatFlows) (`chatflows/gpt-6.3-astra`).
  - `AGENTS.md`: Update the source map, tracking and fit requirements, background search lifecycle, solver conventions and configuration guidance. Model: GPT-6.3 Astra (ChatFlows) (`chatflows/gpt-6.3-astra`).
  - `docs/verification.md`: Document the measurement and solver assumptions, simulated results and live calibration checks using known targets and debug fit data. Model: GPT-6.3 Astra (ChatFlows) (`chatflows/gpt-6.3-astra`).
  - `changelog.md`: Recorded this task and its model attribution. Model: GPT-6.3 Astra (ChatFlows) (`chatflows/gpt-6.3-astra`).
  - Model: DeepSeek V4.1 Flash (`agentrouter/deepseek-v4.1-flash`) and GPT-6.3 Astra (ChatFlows) (`chatflows/gpt-6.3-astra`).
  - Validation: Verified the local use callback, entity spawn and position codec against cached Fabric and Minecraft 26.2 bytecode. After resolving the missing fit method and local-use test fixture, `.\gradlew.bat build --rerun-tasks --console=plain` passed all 124 tests across 14 suites with no skips. Checked the client metadata, version and all main classes in `build/libs/autoeyes-26.2.jar`. `git diff --check` passed and all 32 changed paths were accounted for. Seven exhaustive comparisons matched the solver's best chunk and probability. At 0.01 degrees the external replay ranked 1,000/1,000 same-target pairs correctly, 952 at or above 90% confidence, excluding 54 target switches. Sparse replays passed at 1, 8 and 16 ticks for target distances from 0.5 to 1,800 blocks. Both world-edge probes completed; the 500-world guidance simulation stayed inside the reset distance. Live multiplayer calibration, interactive chat, settings, optional-mod combinations and session transitions were not checked because no interactive Fabric session was available.

- **2026-12-22 - Address PR review findings and harden launch-anchor and identity tests.**
  - `src/main/java/com/autoeyes/LineFit.java`: Added `project` to place the validated launch estimate on the fitted ray, removing solver-origin bearing disagreement for positions accepted within the 0.35-block tolerance.
  - `src/main/java/com/autoeyes/EyeSession.java`: Extracted `anchoredThrow` to validate and project the launch estimate in one testable step, and used it from `finish` so solver origins and throw positions stay consistent.
  - `src/test/java/com/autoeyes/EyeTrackerTest.java`: Extended reappearance suppression and post-cap tests through another full tracking window and corrected the suppression comment.
  - `src/test/java/com/autoeyes/PlayerPathTest.java`: Added an end-to-end launch-anchor test covering `PlayerPath` selection, projection, and missing-path rejection.
  - `src/test/java/com/autoeyes/LineFitTest.java`: Added projection coverage for the fitted ray.
  - `src/test/java/com/autoeyes/MinecraftMechanicsTest.java`: Updated simulated vanilla flights to record the player path and use production launch anchoring instead of constructing throws from ground-truth origins.
  - `AGENTS.md` and `docs/verification.md`: Documented projection onto the fitted ray, clarified the shared launch/player position wording, corrected stale release-check timing and eight-block wording, and stated the 128-tick modified-server delay.
  - `changelog.md`: Merged the duplicate `### Fixed` sections and recorded this task, its model attribution, and validation.
  - Model: DeepSeek V4.1 Flash 1214 Free (`opencode/deepseek-v4.1-flash-free`).
  - Validation: `.\gradlew.bat build --rerun-tasks --console=plain` passed; JUnit XML reports 40 tests across 7 suites with zero failures, errors, or skips, and packaging completed. `git diff --check` reported no whitespace errors. No interactive Fabric client check was run because no live game session was available.

- **2026-12-21 - Preserve launch positions through the maximum tracked eye flight.**
  - `src/main/java/com/autoeyes/EyeTracker.java`: Bound each eye to 128 observed ticks as well as 128 samples, completing on disappearance or at the tick cap so long-lived entities cannot outlast the player-path history.
  - `src/main/java/com/autoeyes/PlayerPath.java`: Retain 129 positions, covering the tracker’s 128-tick observation window plus one preceding launch tick.
  - `src/test/java/com/autoeyes/EyeTrackerTest.java` and `src/test/java/com/autoeyes/PlayerPathTest.java`: Verify that tracking completes at the cap and the launch position remains selectable while the player moves away throughout the maximum flight.
  - `AGENTS.md` and `docs/verification.md`: Updated the observation bound, completion behavior, and remaining late-visibility limitation.
  - `changelog.md`: Recorded this fix, its model attribution, and validation.
  - Model: GPT-6.1 Sol (`jarvis/gpt-6.1-sol`).
  - Validation: `PlayerPathTest.keepsLaunchPositionUntilMaximumLengthEyeFlightCompletes` failed at the launch-position assertion with the original 110-position history and passed with the 129-position history (128 observed ticks plus the preceding launch tick). `gradlew.bat build --rerun-tasks --console=plain` passed with 38 tests across 7 suites, zero failures, errors, or skips, and packaging completed. `git diff --check` passed; no in-game client check was run because no live game session was available.

- **2026-12-21 - Remove dead ray-origin helper and release discarded eye state immediately.**
  - `src/main/java/com/autoeyes/PlayerPath.java`: Removed the unused `startedHere` method now that the session validates and locates rays through `findStart`.
  - `src/main/java/com/autoeyes/EyeTracker.java`: Made `discardMeasurements` record pending eye identities in the bounded cache and clear the tracked map immediately, removing the redundant `done` flag; reset and arrival no longer retain discarded measurements until the eyes disappear.
  - `src/test/java/com/autoeyes/PlayerPathTest.java`: Updated origin-validation assertions to use `findStart`, including checking the selected launch coordinates.
  - `changelog.md`: Recorded this cleanup and its model attribution.
  - Model: DeepSeek V4.1 Flash (`agentrouter/deepseek-v4.1-flash`).
  - Validation: `.\gradlew.bat build --rerun-tasks --console=plain` passed; JUnit XML reports 37 tests across 7 suites with zero failures, errors, or skips. No interactive Fabric client check was run because no live game session was available.

- **2026-12-15 - Fix boat eye selection and bound retained eye identities.**
  - `src/main/java/com/autoeyes/EyeSession.java`: Intersect the player's view ray with eye bounding boxes and clip it at the nearest block, rejecting off-center and obscured eyes while supporting the non-pickable Eye of Ender entity.
  - `src/main/java/com/autoeyes/EyeTracker.java`: Bound the recently finished or ignored eye UUID cache to 1,024 entries, preventing session-long growth while retaining recent duplicate suppression; clarified the class documentation.
  - `src/test/java/com/autoeyes/EyeTrackerTest.java`: Verify the UUID cache evicts its oldest identity and continues suppressing the most recent ignored identity.
  - `docs/verification.md`: Correct the boat aiming description to match the ray and block-occlusion behavior.
  - `AGENTS.md`: Document the ray and block-occlusion check and bounded identity-cache behavior.
  - `changelog.md`: Recorded this task and its model attribution.
  - Model: GPT-6 Astra (`jarvis/gpt-6-astra`).
  - Validation: .\gradlew.bat build --console=plain passed; test reports contain 37 tests with zero failures or errors. Inspected Minecraft 26.2 eye pickability, block clipping, and bounding-box ray APIs with javap. An interactive Fabric client check was not run because no game session was available.

- **2026-12-15 - Fix chat advice rounding and zero-direction heading.**
  - `src/main/java/com/autoeyes/ChatReporter.java`: Rounded suggested sidestep distances up instead of to the nearest ten, so advice never falls below the needed separation; cached the throw heading instead of computing it twice.
  - `src/main/java/com/autoeyes/Angles.java`: Returned north for a zero-length direction in `headingOf` instead of letting `atan2(0, -0.0)` report south.
  - `docs/verification.md`: Corrected the documented proximity heuristic from 13 blocks to the actual 16-block `MAX_START_DISTANCE`.
  - Model: DeepSeek V4.1 Flash Fast (`Freebuff`, exact provider/model ID unavailable).
  - Validation: `./gradlew build --console=plain` passed with the test task executed; no interactive Fabric client was opened.

- **2026-12-15 - Fix reset, undo, and movement-origin state bugs.**
  - `src/main/java/com/autoeyes/EyeSession.java`: Made automatic distance-based new searches discard pending tracker samples, matching reset behavior; cleared stale `finalPrinted` state when a solve returns no candidates; computed sidestep guidance from the player's throw position instead of the fitted ray centroid; printed the final stronghold message (and set `finalPrinted`) when undo restores confidence above the threshold instead of leaving it suppressed.
  - `src/main/java/com/autoeyes/EyeTracker.java`: Cleared queued completions in `clear()` so tracker state is fully reset.
  - `src/main/java/com/autoeyes/StrongholdSolver.java`: Added an early exit in `rawDensity` once a chunk is inside no ring, reducing prior-loop work without changing results.
  - Model: DeepSeek V4.1 Flash Fast (`Freebuff`, exact provider/model ID unavailable).
  - Validation: `./gradlew build --console=plain` passed with the test task executed; no interactive Fabric client was opened.

- **2026-12-15 - Fix undo state and optimize solver loops.**
  - `src/main/java/com/autoeyes/EyeSession.java`: Restored `finalPrinted` after `/eyes undo` when the remaining throws still meet the confidence threshold, so arrival detection stays active; removed the unreachable NaN check after `LineFit`; hoisted player coordinates out of the per-entity scan loop, cached `chunkPosition()`, and reused the converted angle in the sidestep calculation.
  - `src/main/java/com/autoeyes/StrongholdSolver.java`: Removed dead zero-weight branches from `prior`, precomputed ring squared bounds and density factors, replaced per-candidate `Scored` allocations with a reusable weight array, and reordered/hoisted corridor distance and ring checks to avoid repeated work.
  - Model: DeepSeek V4.1 Flash Fast (`Freebuff`, exact provider/model ID unavailable).
  - Validation: `./gradlew build --console=plain` passed with the test task executed; no interactive Fabric client was opened.

- **2026-12-13 - Fix eye tracking and numerical edge cases; reduce solver work.**
  - `src/main/java/com/autoeyes/EyeTracker.java`: Extracted Minecraft-independent tracking with reusable completion storage. Wait for six distinct samples before completing a moving eye, remember handled and initially distant eyes until disappearance, and finish iteration before reporting measurements. Reset can discard samples without reacquiring the same eye.
  - `src/main/java/com/autoeyes/EyeSession.java`: Integrated the tracker, cleared measurements on disconnect or client-level replacement, cleared stale predictions before solving, and measured automatic search-reset distance using player throw positions instead of fitted sample centers. Removed the per-tick seen-ID set.
  - `src/main/java/com/autoeyes/StrongholdSolver.java`: Handled empty measurement lists and rejected invalid numeric inputs. Replaced the fixed 25,280-block ray cap with clipping to the stronghold region so distant players can still find candidates. Skipped repeated chunk neighborhoods, moved invariant trigonometry out of loops, used squared distances for the nearest-target bound, and selected the top three candidates without a full sort or a separate weight array while retaining normalization over all scored candidates.
  - `src/main/java/com/autoeyes/Angles.java`: Normalized negative headings before indexing compass labels, preventing array-index errors.
  - `src/main/java/com/autoeyes/LineFit.java`: Rejected stationary, malformed, and non-finite samples and non-finite fits so invalid bearings cannot enter the solver.
  - `src/main/java/com/autoeyes/EyeConfig.java`: Replaced non-finite bearing-error settings with the default and centralized setting defaults and bounds.
  - `src/main/java/com/autoeyes/ClothScreen.java`: Reused configuration constants so screen limits and defaults stay consistent with persisted configuration.
  - `build.gradle`: Added Maven Central, JUnit Jupiter test dependencies, the platform launcher, and JUnit Platform test execution. Runtime mod dependencies remain unchanged.
  - `gradle.properties`: Added the centralized JUnit version.
  - `src/test/java/com/autoeyes/AnglesTest.java`: Added compass normalization, cardinal conversion, and angle-wrapping regression tests.
  - `src/test/java/com/autoeyes/LineFitTest.java`: Added fit-direction, negative-coordinate, stationary-sample, and non-finite-sample regression tests.
  - `src/test/java/com/autoeyes/EyeConfigTest.java`: Added non-finite JSON bearing-error and finite setting-bound regression tests without writing user configuration.
  - `src/test/java/com/autoeyes/StrongholdSolverTest.java`: Added empty/invalid input, intersecting rays in all quadrants, distant-player, probability-ordering, and probability-normalization regression tests.
  - `src/test/java/com/autoeyes/EyeTrackerTest.java`: Added fast-eye sample collection, reset during flight, ignored distant eyes, disappearance handling, and duplicate-position regression tests.
  - `AGENTS.md`: Updated the source map, tracking lifecycle, solver contract and optimizations, shared configuration constants, and regression-test instructions.
  - Model: GPT-6.1 Sol (`xingchi/gpt-6.1-sol`).
  - Validation: The original Gradle build passed with no tests; the new numerical/configuration tests reproduced six failures before fixes. After fixes, `./gradlew build --console=plain` passed with all 16 JUnit tests. An isolated before/after Java probe compared 45 solver scenarios across three bearing-error settings, three origins, and five bearings: candidate order and probabilities matched to 12 decimal places. In one local warmed timing sample (15 measured solves), representative solver median time fell from 4.718 ms to 2.471 ms; this is a local measurement, not a general performance guarantee. Fabric client, chat, world-transition, and optional-mod present/absent checks were not run because no interactive game session was available.

- **2026-12-13 - Verify Minecraft mechanics and fix settings command timing.**
  - `src/main/java/com/autoeyes/EyeCommands.java`: Deferred command-requested settings to the end of the client tick because Minecraft closes chat after synchronous command execution. Avoided returning to the submitted chat screen and discarded pending requests after leaving the world.
  - `src/main/java/com/autoeyes/StrongholdSolver.java`: Corrected the class documentation to describe inspiration from Ninjabrain Bot and acknowledge point-density and candidate-corridor approximations; no numerical behavior changed in this review.
  - `src/test/java/com/autoeyes/MinecraftMechanicsTest.java`: Added checks using Minecraft 26.2's locate-position method, actual eye velocity helper, movement packet codec, and relative-position codec. Covered negative chunk corners, networked trajectory measurements and target ranking in four quadrants, low confidence with nearly parallel throws, and core class loading/command callback registration without either optional integration.
  - `docs/verification.md`: Recorded the version-specific documentation/source comparison, the confirmed settings timing issue, exact game mechanics inspected, solver approximations, evidence limits, and remaining client checks with reference links.
  - `AGENTS.md`: Documented deferred settings opening, approximate solver confidence, the review reference, and Minecraft-backed regression checks and their update requirements.
  - Model: GPT-6.1 Sol (`xingchi/gpt-6.1-sol`).
  - Validation: Compared Fabric 26.2, Mod Menu 26.2, Cloth Config, Fabric Loader 0.20.1, and pinned Ninjabrain Bot sources; inspected the exact cached Minecraft 26.2 bytecode and bundled stronghold structure/tag JSON. The first mechanics test used nearly parallel throws and failed an exact-chunk expectation while reporting only 5.7% best-candidate confidence; corrected the cross-bearing test geometry and retained the parallel case as a low-confidence check. Final `./gradlew build --console=plain` passed; JUnit XML confirms 20 tests, zero failures/errors. Inspected `build/libs/autoeyes-1.0.0.jar`: command implementation present; test and optional-library classes absent. Reviewed documentation paths and change-history coverage. An interactive Fabric client was unavailable, so real throw/chat/settings behavior and optional-mod combinations were not exercised in-game; the absent-integration check covers JVM loading and callback registration only.
