# Minecraft 26.2 compatibility review

Reviewed on 2026-12-13 against the configured Minecraft 26.2 jar, Fabric documentation for 26.2, Fabric Loader 0.20.1 source, and the integration documentation below. Measurement and solver notes updated on 2026-12-23.

Auto Eyes has a viable client-side measurement pipeline for vanilla stronghold generation. This review establishes API compatibility and checks game mechanics; it does not establish that every interaction works in a running Fabric client or that the displayed confidence percentages are calibrated in multiplayer.

## API and build compatibility

| Area | Finding | Reference |
| --- | --- | --- |
| Java and Loom | Java 25 and `net.fabricmc.fabric-loom` are appropriate for the unobfuscated 26.2 release. The dependency versions resolve and the project compiles. | [Fabric environment setup](https://docs.fabricmc.net/26.2/develop/getting-started/setting-up), [Loom plugin IDs](https://docs.fabricmc.net/26.2/develop/loom/#plugin-ids) |
| Client entry point | `environment: client` and the `client` entry point match the loader metadata format. | [Fabric metadata](https://docs.fabricmc.net/26.2/develop/loader/fabric-mod-json) |
| Sampling | `END_CLIENT_TICK` is an appropriate client callback. Inspection of 26.2 `ClientLevel.entitiesForRendering()` confirms that it returns all loaded entities, so sampling is independent of camera visibility. | [ClientTickEvents source](https://github.com/FabricMC/fabric/blob/26.2/fabric-lifecycle-events-v1/src/client/java/net/fabricmc/fabric/api/client/event/lifecycle/v1/ClientTickEvents.java) |
| Commands | The client command registration callback and `ClientCommands.literal` match the documented API. | [Fabric client commands](https://docs.fabricmc.net/26.2/develop/commands/basics#client-commands) |
| Mod Menu | The `modmenu` entry point, `ModMenuApi`, and config screen factory follow the documented integration. | [Mod Menu 26.2 Java API](https://github.com/TerraformersMC/ModMenu/blob/26.2/README.md#java-api) |
| Cloth Config | A fresh builder, parent screen, save consumers, and saving runnable follow the documented lifecycle. The saving runnable runs after the consumers update the configuration fields. | [Screen construction](https://shedaniel.gitbook.io/cloth-config/using-cloth-config/creating-a-config-screen), [Saving](https://shedaniel.gitbook.io/cloth-config/using-cloth-config/saving-the-config) |
| Optional dependencies | `compileOnly` keeps the integrations out of the runtime dependency set. Loader stores custom entry points without immediately instantiating them; Mod Menu requests its own entry points. Calls to the Cloth screen are guarded by a loaded-mod check. | [Loader entry point storage](https://github.com/FabricMC/fabric-loader/blob/0.20.1/src/main/java/net/fabricmc/loader/impl/entrypoint/EntrypointStorage.java) |

### Confirmed command issue and correction

Fabric executes client commands synchronously from `ClientPacketListener.sendCommand`. Minecraft 26.2 `ChatScreen.keyPressed` calls `handleChatInput` and then closes the screen when submitting ordinary chat. Opening settings inside the command handler therefore lets chat immediately replace the settings screen.

`EyeCommands` now records a request and opens settings at the end of the client tick, after chat submission finishes. The submitted chat screen is not used as a return screen. Source inspection confirms the ordering; opening, saving, and closing the screen still need an interactive Fabric check.

## Minecraft mechanics

The following facts were checked directly with `javap -c -p` against the exact merged 26.2 game jar used by Gradle, rather than inferred from older mappings:

- `EnderEyeItem.use` finds a structure in `minecraft:eye_of_ender_located`, spawns the eye at the player's X/Z, and calls `signalTo` with the lower corner of the located block position. The bundled tag contains only `minecraft:stronghold`.
- `StructurePlacement.getLocatePos` returns the chunk's minimum X/Z plus its locate offset. The bundled stronghold placement has no locate offset, so the eye targets `(chunkX * 16, chunkZ * 16)`, including for negative chunks. Display coordinates at local `(4, 4)` are a separate navigation point in that chunk.
- `EyeOfEnder.signalTo` uses a flight target 12 horizontal blocks toward a distant stronghold and 8 blocks above the spawn. `tick` updates server velocity toward that target; client ticks advance by the received velocity. The server discards the entity after its life exceeds 80 ticks.
- The eye entity type uses an update interval of four server ticks. Movement packets use `Vec3.LP_STREAM_CODEC`; relative positions use `VecDeltaCodec` at 1/4096-block resolution. Client positions therefore combine server corrections and extrapolation, rather than being independent perfect observations on every tick.
- `Entity.recreateFromPacket` initializes the position codec from spawn coordinates. `ClientPacketListener.handleMoveEntity` updates its base when relative corrections arrive. Sampling `getPositionCodec().getBase()` skips extrapolated motion. Multiple corrections in a client tick yield only the last observed base.
- Fabric's `UseItemCallback` runs before ordinary use. The client records eligible local Ender Eye uses from either hand and returns `PASS`. The tracker matches new eyes to uses no more than 20 client ticks old, choosing the closest plausible pair first within a scan. The allowance starts at two blocks and grows by 0.25 per tick. One use can claim one eye. An ignored UUID cannot be claimed on a later tick while in the recent-ID cache.
- The bundled stronghold structure set uses `count: 128`, `distance: 32`, and `spread: 3`. `ChunkGeneratorStructureState.generateRingPositions` uses the radial range `32 * (4 + 6 * ring +/- 1.25)` and searches preferred biomes within 112 blocks. These match the solver's eight rings and seven-chunk snapping radius.
- `ChunkGenerator` selects the nearest generated stronghold using chunk centers (local `8,8`) and the player's floored block position, then returns the locate position at the corner. The last ring contains nine structures spaced at 36 degrees, leaving a 72-degree gap. The solver accounts for that gap when bounding distance.

`MinecraftMechanicsTest` exercises the actual game's locate-position method, private velocity update, movement packet codec, and relative-position codec with the mod's tracker, line fit, and solver. Throws separated across the bearing identify the expected chunk in all four quadrants. A nearly parallel pair keeps confidence below the default final-message threshold. The test also checks that the main client class loads and command callbacks register with both optional integrations absent from the test runtime. Its simulated packet schedule is deterministic; it is not a live server/client transport test. `EyeTracker` keeps sampling through the simulated 80-tick eye lifetime and fits the full flight before completion.

## Solver model and limits

The ring counts, radial density proportional to `1/r` and snapping offset weights for `i = -26..30` draw on the [Ninjabrain Bot constants](https://github.com/Ninjabrain1/Ninjabrain-Bot/blob/44cc82c89ece79fcfad2b9ffb1c8ede5ec8dae16/src/main/java/ninjabrainbot/model/datastate/stronghold/StrongholdConstants.java), [ring iterator](https://github.com/Ninjabrain1/Ninjabrain-Bot/blob/44cc82c89ece79fcfad2b9ffb1c8ede5ec8dae16/src/main/java/ninjabrainbot/model/datastate/stronghold/RingIterator.java), and [prior](https://github.com/Ninjabrain1/Ninjabrain-Bot/blob/44cc82c89ece79fcfad2b9ffb1c8ede5ec8dae16/src/main/java/ninjabrainbot/model/datastate/statistics/Prior.java).

Auto Eyes is inspired by that model, with these practical limits:

- Auto Eyes integrates radial density over each rounding cell using numerical quadrature, then convolves it with the biome offset weights. It estimates the probability of no closer competitor from the latest launch, approximating competitors as independently distributed over annuli expanded for rounding and snapping. Actual angles are correlated, and the real biome map is unknown.
- Every throw contributes a distance bound and a five-sigma bearing cone. The solver scans their intersection row by row within the rings and checks exact errors before ranking. Streaming normalization includes every scored candidate. Up to 24 inform the movement suggestion; up to three appear in chat. Tails beyond five sigma are omitted.
- The configured error defaults to `0.01` degrees for new configurations. Saved values such as `0.05` remain in effect. Each throw can increase its own error floor. The default is based on simulated full flights; it has not been calibrated against live multiplayer data.
- `PlayerPath` checks positions within one tick and 0.5 blocks of the local use. The closest eligible position within 0.35 blocks of the line is projected onto it for bearing calculations. Distances use the recorded launch position because even a small projection can change its block coordinates. Minecraft provides no owner ID: simultaneous nearby launches can still be ambiguous, cancelled uses can leave a short-lived match, and long spawn delays can lose a real throw.
- Eye measurements complete when the eye disappears or after 128 tracked ticks, so a vanilla report arrives after the full flight, roughly four seconds, rather than after an eight-block baseline; a modified server that keeps an eye alive longer than 128 tracked ticks receives a measurement based on at most the first 128 observed ticks (about 6.4 seconds).
- A measurement needs at least four distinct positions along the fitted line, with both end-to-end distance and projected span at least 0.1 blocks. `LineFit.minimumError` combines the 1/4096-block packet resolution with the perpendicular residual and the spread of the samples. Fewer observations, large gaps and missing quarters of the flight increase the error floor. Tracks exceeding the one-degree reliability limit are rejected. A short flight can still contribute when its positions support a bearing.
- A contradictory but individually plausible throw is held aside and suspends arrival. A throw compatible with the accepted history drops that anomaly. Two conflicting throws that fit one another, taken more than one block apart within the reset limit, start a new search together. This is evidence for a target switch, not proof. `/eyes undo` removes the last accepted throw and drops the pending one. `/eyes reset` starts fresh.
- A confirmed chunk is revoked if the latest result falls below threshold or disappears. An updated confirmed chunk is announced again. Movement hints score the angular separation of likely chunk pairs on both sides, weighted by their probabilities. They stop at 98% of possible separation credit to avoid long detours for unlikely pairs, or use the best reachable improvement. This score is separate from the prediction confidence. Destinations stay within 600 blocks of launch and at least 16 blocks inside the reset radius. The distance and compass direction in chat are relative to the player's position when the result arrives.
- Ring constants assume vanilla world generation. Data packs or servers that change the structure tag, placement, or eye movement can invalidate the estimates.

## Deterministic checks (2026-12-23)

An external replay used Java `Random(20261223)` to draw first-ring radii and orientations, synthetic biome offsets, and launches within 250 blocks of each axis. The second throw was 64 blocks perpendicular to the first. After excluding 54 pairs that changed nearest target, 1,000 pairs remained. The replay used the game's velocity update, relative position codec at four-tick intervals, and the mod's local-use, tracking, fitting and ranking code. The 99th percentile absolute bearing error across the 2,000 flights was 0.000583 degrees.

| Configured error (degrees) | Correct first choice | At least 90% confidence | Wrong at or above 90% |
| --- | ---: | ---: | ---: |
| 0.01 | 1,000 | 952 | 0 |
| 0.05 | 986 | 61 | 0 |

The replay also varied how often the client observed the latest decoded position, sampling once every 1, 8 or 16 ticks. At each interval it accepted all 100 trajectories at each tested target distance of 0.5, 1, 2, 4 and 1,800 blocks. It rejected all trajectories with a target just 0.1 blocks away because the observed travel was too short. This checks sparse observations, not real network timing.

For seven representative inputs, a separate exhaustive scan using the same prior and distance bounds agreed with the row-based search on the best chunk and its normalized probability to within `1e-9`. The cases included negative coordinates, an off-axis cone, a snapped boundary chunk and a launch near the world border. This comparison checks enumeration and normalization, not the assumptions of the prior.

In a separate 500-world simulation with exact bearings, the default 0.01-degree setting and a 1,000-block reset distance, stopping at 98% separation credit reduced the median suggested move from 189.6 to 29.7 blocks. Target switches fell from 85 to 16. All 484 remaining pairs ranked the intended chunk first. These checks use synthetic worlds and do not establish live accuracy.

## Live bearing calibration

Use a vanilla test world with known stronghold start chunks. At each launch, record the target returned by `/locate structure minecraft:stronghold` from that position. Compare with the chunk corner, not the clickable navigation point at local `(4,4)`. Record whether the nearest target changed between launches. Keep those pairs separate when evaluating same-target confidence.

With debug logging enabled for `autoeyes`, collect the `Eye fit:` lines from the client log. For a logged origin `(x,z)` and known target corner `(tx,tz)`, the absolute error in degrees is `abs(Angles.difference(Angles.bearingOf(tx - x, tz - z), bearing))`. The logged bearing uses the solver convention. Chat displays a compass heading instead. Keep the baseline, sample count, RMS residual and effective sigma with each error.

Repeat stationary and moving launches, short flights near the target, and perpendicular second throws at 64 and 200 blocks. Test integrated and remote servers separately and record latency and packet batching when available. Include rejected throws, target switches, and nearby players' throws when evaluating coverage. For each scenario, report median and 99th-percentile absolute error, correct top choices, and wrong predictions among results at or above 90%. Use a separate set of worlds to check any fitted error settings. These live checks are pending.

## Remaining runtime checks

No interactive Minecraft session was available for this review. A release check should exercise a real throw and a second throw from the suggested position, chat coordinate copying, reset/undo, disconnect and dimension transitions, arrival, and settings persistence. It should also confirm that a throw reports after the eye disappears (roughly four seconds for a vanilla flight), that a nearby player's eye is ignored, and that an eye thrown near its stronghold is still reported when it disappears. Check the optional integrations with both present, either one present, and neither present. Compilation and the regression suite do not replace those checks.
