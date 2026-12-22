# Minecraft 26.2 compatibility review

Reviewed on 2026-12-13 against the configured Minecraft 26.2 jar, Fabric documentation for 26.2, Fabric Loader 0.20.1 source, and the integration documentation below.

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
- The eye's horizontal velocity is always exactly towards the target, so its client positions lie on one straight ray. Because the eye spawns at the thrower's X/Z, that ray passes through the thrower's position at the moment of the throw. `EyeTracker` completes on disappearance or after 128 observed ticks, and `PlayerPath` records 129 positions to cover that window plus one preceding launch tick. `EyeSession` accepts a fitted ray only when it passes within 0.35 blocks of one of those positions, then chooses the accepted position nearest the player's position when tracking began as the launch estimate and projects it onto the fitted ray. Solver likelihoods use that projected origin rather than the fitted line's midpoint. A ray from another player that happens to pass that close points the same way, so it carries the same bearing.
- The bundled stronghold structure set uses `count: 128`, `distance: 32`, and `spread: 3`. `ChunkGeneratorStructureState.generateRingPositions` uses the radial range `32 * (4 + 6 * ring +/- 1.25)` and searches preferred biomes within 112 blocks. These match the solver's eight rings and seven-chunk snapping radius.
- `ChunkGenerator` selects the nearest generated stronghold using chunk centers and the player's block position, then returns the locate position at the corner. The solver's maximum-distance cutoff is an approximation taken from Ninjabrain's model.

`MinecraftMechanicsTest` exercises the actual game's locate-position method, private velocity update, movement packet codec, and relative-position codec with the mod's tracker, line fit, and solver. Throws separated across the bearing identify the expected chunk in all four quadrants. A nearly parallel pair keeps confidence below the default final-message threshold. The test also checks that the main client class loads and command callbacks register with both optional integrations absent from the test runtime. Its simulated packet schedule is deterministic; it is not a live server/client transport test. `EyeTracker` keeps sampling through the simulated 80-tick eye lifetime and fits the full flight before completion.

## Solver model and limits

The ring counts, radial density proportional to `1/r`, snapping offset weights for `i = -26..30`, and maximum-distance formula match the corresponding [Ninjabrain Bot constants](https://github.com/Ninjabrain1/Ninjabrain-Bot/blob/44cc82c89ece79fcfad2b9ffb1c8ede5ec8dae16/src/main/java/ninjabrainbot/model/datastate/stronghold/StrongholdConstants.java), [ring iterator](https://github.com/Ninjabrain1/Ninjabrain-Bot/blob/44cc82c89ece79fcfad2b9ffb1c8ede5ec8dae16/src/main/java/ninjabrainbot/model/datastate/stronghold/RingIterator.java), and [prior](https://github.com/Ninjabrain1/Ninjabrain-Bot/blob/44cc82c89ece79fcfad2b9ffb1c8ede5ec8dae16/src/main/java/ninjabrainbot/model/datastate/statistics/Prior.java).

Auto Eyes is inspired by that model, with these practical limits:

- Ninjabrain integrates density across each chunk. Auto Eyes evaluates point densities before snapping; differences matter most near ring boundaries.
- Candidate corridors truncate the Gaussian tails and cap their width at 24 chunks. Normalization covers all scored candidates, but excludes candidates outside those corridors. Broad error settings and distant throws can therefore omit probability mass.
- The configured bearing error is an assumption. This review does not establish that `0.05` degrees is statistically calibrated across latency, packet batching, or modified servers. Repeated extrapolated positions are correlated.
- Eye attribution uses geometry, not proximity: the fitted ray must pass within 0.35 blocks of a position the player occupied during the eye's tracked lifetime. The 129-position history covers the tracker's 128-tick observation bound and one preceding launch tick; a longer delay before the eye first becomes visible can still cause a genuine throw to be rejected. The eligible player position nearest the first-seen position estimates the launch point used to score candidate bearings and is projected onto the fitted ray so the solver origin agrees with the measured bearing. A ray from another player that meets the test has the same bearing for this player, while one that does not is ignored silently; server/client timing can also leave small error in the launch estimate.
- Eye measurements complete when the eye disappears or after 128 tracked ticks, so a vanilla report arrives after the full flight, roughly four seconds, rather than after an eight-block baseline; a modified server that keeps an eye alive longer than 128 tracked ticks receives a measurement based on at most the first 128 observed ticks (about 6.4 seconds).
- Every retained throw is assumed to target the same stronghold. Crossing into another stronghold's nearest region can violate this assumption even when the reset-distance threshold is not exceeded; `/eyes reset` starts a fresh search.
- Ring constants assume vanilla world generation. Data packs or servers that change the structure tag, placement, or eye movement can invalidate the estimates.

## Remaining runtime checks

No interactive Minecraft session was available for this review. A release check should exercise a real throw and a second throw from the suggested position, chat coordinate copying, reset/undo, disconnect and dimension transitions, arrival, and settings persistence. It should also confirm that a throw reports after the eye disappears (roughly four seconds for a vanilla flight), that a nearby player's eye is ignored, and that an eye thrown near its stronghold is still reported when it disappears. Check the optional integrations with both present, either one present, and neither present. Compilation and the regression suite do not replace those checks.
