package com.autoeyes;

import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;
import net.minecraft.SharedConstants;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderSet;
import net.minecraft.network.protocol.game.ClientboundSetEntityMotionPacket;
import net.minecraft.network.protocol.game.VecDeltaCodec;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.entity.projectile.EyeOfEnder;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.levelgen.structure.placement.ConcentricRingsStructurePlacement;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

/** Checks the measurement pipeline against the configured game's movement and packet codecs. */
class MinecraftMechanicsTest {
	private static final int EYE_LIFETIME_TICKS = 80;
	private static final int POSITION_UPDATE_INTERVAL = 4;
	private static final double MIN_POSITION_DELTA_SQR = 7.62939453125E-6;

	@BeforeAll
	static void bootstrapMinecraft() {
		SharedConstants.tryDetectVersion();
		Bootstrap.bootStrap();
	}

	@Test
	void vanillaLocatePositionsAreChunkCornersIncludingNegativeChunks() {
		ConcentricRingsStructurePlacement placement = placement();
		for (int cx : new int[]{-80, 80}) {
			for (int cz : new int[]{-80, 80}) {
				BlockPos target = placement.getLocatePos(new ChunkPos(cx, cz));
				assertEquals(cx * 16, target.getX());
				assertEquals(cz * 16, target.getZ());
			}
		}
	}

	@Test
	void coreCommandsRegisterWithoutOptionalIntegrations() throws ClassNotFoundException {
		assertThrows(ClassNotFoundException.class, () -> Class.forName("me.shedaniel.clothconfig2.api.ConfigBuilder"));
		assertThrows(ClassNotFoundException.class, () -> Class.forName("com.terraformersmc.modmenu.api.ModMenuApi"));
		assertNotNull(Class.forName("com.autoeyes.AutoEyesClient"));
		assertDoesNotThrow(() -> EyeCommands.register(new EyeSession()));
	}

	@Test
	void networkedVanillaTrajectoriesIdentifyTheStrongholdInEachQuadrant() throws ReflectiveOperationException {
		Method updateMovement = EyeOfEnder.class.getDeclaredMethod("updateDeltaMovement", Vec3.class, Vec3.class, Vec3.class);
		updateMovement.setAccessible(true);
		for (int cx : new int[]{-80, 80}) {
			for (int cz : new int[]{-80, 80}) {
				Vec3 destination = Vec3.atLowerCornerOf(placement().getLocatePos(new ChunkPos(cx, cz)));
				Vec3 origin = new Vec3(33.25, 64, -51.5);
				EyeThrow first = measureTrajectory(origin, destination, updateMovement);
				// Move across the bearing so the second measurement constrains distance in every quadrant.
				Vec3 secondOrigin = origin.add(320 * Integer.signum(cz), 0, -320 * Integer.signum(cx));
				EyeThrow second = measureTrajectory(secondOrigin, destination, updateMovement);
				assertEquals(EyeConfig.DEFAULT_STANDARD_DEVIATION, first.sigma(EyeConfig.DEFAULT_STANDARD_DEVIATION), 1e-12);
				StrongholdSolver.Result result = StrongholdSolver.solve(List.of(first, second),
						EyeConfig.DEFAULT_STANDARD_DEVIATION);
				assertNotNull(result);
				String scenario = "Target " + cx + ", " + cz + "; bearings " + first.angle + ", " + second.angle
						+ "; best " + result.best.chunkX + ", " + result.best.chunkZ + " at " + result.best.probability;
				assertEquals(cx, result.best.chunkX, scenario);
				assertEquals(cz, result.best.chunkZ, scenario);
			}
		}
	}

	@Test
	void nearlyParallelNetworkedThrowsKeepConfidenceBelowTheDefaultThreshold() throws ReflectiveOperationException {
		Method updateMovement = EyeOfEnder.class.getDeclaredMethod("updateDeltaMovement", Vec3.class, Vec3.class, Vec3.class);
		updateMovement.setAccessible(true);
		Vec3 destination = Vec3.atLowerCornerOf(placement().getLocatePos(new ChunkPos(-80, 80)));
		EyeThrow first = measureTrajectory(new Vec3(33.25, 64, -51.5), destination, updateMovement);
		EyeThrow second = measureTrajectory(new Vec3(-203.75, 70, 217.125), destination, updateMovement);
		StrongholdSolver.Result result = StrongholdSolver.solve(List.of(first, second),
				EyeConfig.DEFAULT_STANDARD_DEVIATION);
		assertNotNull(result);
		assertTrue(result.best.probability < EyeConfig.DEFAULT_CONFIDENCE / 100.0);
	}

	@Test
	void fullFlightErrorFloorStaysBelowTheConfiguredDefault() throws ReflectiveOperationException {
		Method updateMovement = EyeOfEnder.class.getDeclaredMethod("updateDeltaMovement", Vec3.class, Vec3.class, Vec3.class);
		updateMovement.setAccessible(true);
		Vec3 destination = Vec3.atLowerCornerOf(placement().getLocatePos(new ChunkPos(-80, 80)));
		SimulatedFlight flight = simulateTrajectory(new Vec3(33.25, 64, -51.5), destination, updateMovement,
				FlightOptions.full());
		assertNotNull(flight.fit());
		assertNotNull(flight.eyeThrow());
		double floor = flight.eyeThrow().sigma(0.0);
		assertTrue(Double.isFinite(floor) && floor > 0.0);
		assertTrue(floor < EyeConfig.DEFAULT_STANDARD_DEVIATION,
				"Full flight floor must fit under the configured default: " + floor);
		assertEquals(EyeConfig.DEFAULT_STANDARD_DEVIATION,
				flight.eyeThrow().sigma(EyeConfig.DEFAULT_STANDARD_DEVIATION), 1e-12);
	}

	@Test
	void batchedCorrectionsStillFitUnderTheDefaultSetting() throws ReflectiveOperationException {
		Method updateMovement = EyeOfEnder.class.getDeclaredMethod("updateDeltaMovement", Vec3.class, Vec3.class, Vec3.class);
		updateMovement.setAccessible(true);
		Vec3 destination = Vec3.atLowerCornerOf(placement().getLocatePos(new ChunkPos(-80, 80)));
		Vec3 origin = new Vec3(33.25, 64, -51.5);
		SimulatedFlight full = simulateTrajectory(origin, destination, updateMovement, FlightOptions.full());
		SimulatedFlight batched = simulateTrajectory(origin, destination, updateMovement,
				new FlightOptions(EYE_LIFETIME_TICKS, 8, -1, -1));
		assertNotNull(full.eyeThrow());
		assertNotNull(batched.fit());
		assertNotNull(batched.eyeThrow(), "Two corrections in one client tick must still leave a usable base series");
		assertTrue(batched.measurement().samples.size() < full.measurement().samples.size());
		double batchedFloor = batched.eyeThrow().sigma(0.0);
		assertTrue(Double.isFinite(batchedFloor) && batchedFloor > 0.0);
		assertTrue(batchedFloor < EyeConfig.DEFAULT_STANDARD_DEVIATION,
				"Batched corrections should remain usable at the default: " + batchedFloor);
		assertEquals(EyeConfig.DEFAULT_STANDARD_DEVIATION,
				batched.eyeThrow().sigma(EyeConfig.DEFAULT_STANDARD_DEVIATION), 1e-12);
	}

	@Test
	void omittedAndDroppedPositionCorrectionsAreHandledConservatively() throws ReflectiveOperationException {
		Method updateMovement = EyeOfEnder.class.getDeclaredMethod("updateDeltaMovement", Vec3.class, Vec3.class, Vec3.class);
		updateMovement.setAccessible(true);
		Vec3 destination = Vec3.atLowerCornerOf(placement().getLocatePos(new ChunkPos(-80, 80)));
		Vec3 origin = new Vec3(33.25, 64, -51.5);
		SimulatedFlight full = simulateTrajectory(origin, destination, updateMovement, FlightOptions.full());
		assertNotNull(full.eyeThrow());
		double fullFloor = full.eyeThrow().sigma(0.0);

		SimulatedFlight omitted = simulateTrajectory(origin, destination, updateMovement,
				new FlightOptions(EYE_LIFETIME_TICKS, -1, 24, -1));
		assertNotNull(omitted.fit());
		assertNotNull(omitted.eyeThrow(), "An omitted correction widens the floor without corrupting the base");
		double omittedFloor = omitted.eyeThrow().sigma(0.0);
		assertTrue(omittedFloor > fullFloor);
		assertTrue(omittedFloor < EyeConfig.DEFAULT_STANDARD_DEVIATION);

		// A relative correction that never reaches the client advances the server codec base
		// without advancing the client base. Because the missed displacement is along the
		// flight ray, later samples remain collinear and keep the same bearing, but the
		// shortened baseline widens the floor. Real vanilla sends are reliable, so this is
		// a defensive check rather than an expected network event.
		SimulatedFlight dropped = simulateTrajectory(origin, destination, updateMovement,
				new FlightOptions(EYE_LIFETIME_TICKS, -1, -1, 8));
		assertNotNull(dropped.fit());
		assertNotNull(dropped.eyeThrow(), "A dropped correction must not create a spurious bearing");
		Vec3 offset = destination.subtract(origin);
		double expectedBearing = Angles.bearingOf(offset.x, offset.z);
		assertTrue(Math.abs(Angles.difference(dropped.fit().angle, expectedBearing)) < 0.05,
				"A dropped correction along the ray preserves the measured bearing");
		double droppedFloor = dropped.eyeThrow().sigma(0.0);
		assertTrue(droppedFloor > fullFloor);
		assertTrue(droppedFloor < EyeConfig.DEFAULT_STANDARD_DEVIATION);
	}

	@Test
	void partialFlightKeepsAWiderFloorAndVeryShortFlightIsRejected() throws ReflectiveOperationException {
		Method updateMovement = EyeOfEnder.class.getDeclaredMethod("updateDeltaMovement", Vec3.class, Vec3.class, Vec3.class);
		updateMovement.setAccessible(true);
		Vec3 destination = Vec3.atLowerCornerOf(placement().getLocatePos(new ChunkPos(-80, 80)));
		Vec3 origin = new Vec3(33.25, 64, -51.5);
		SimulatedFlight full = simulateTrajectory(origin, destination, updateMovement, FlightOptions.full());
		assertNotNull(full.eyeThrow());

		SimulatedFlight partial = simulateTrajectory(origin, destination, updateMovement,
				new FlightOptions(20, -1, -1, -1));
		assertNotNull(partial.fit());
		assertNotNull(partial.eyeThrow());
		double partialFloor = partial.eyeThrow().sigma(0.0);
		assertTrue(Double.isFinite(partialFloor));
		assertTrue(partialFloor > full.eyeThrow().sigma(0.0));
		assertTrue(partial.eyeThrow().sigma(EyeConfig.DEFAULT_STANDARD_DEVIATION) > EyeConfig.DEFAULT_STANDARD_DEVIATION,
				"A short partial flight must widen its own sigma beyond the configured floor");

		SimulatedFlight shortFlight = simulateTrajectory(origin, destination, updateMovement,
				new FlightOptions(8, -1, -1, -1));
		assertNull(shortFlight.fit(), "Too few observed bases cannot support a line");
		assertNull(shortFlight.eyeThrow());
	}

	@Test
	void closeTrajectoryNearTheTargetStaysFiniteAndReasonablyWeighted() throws ReflectiveOperationException {
		Method updateMovement = EyeOfEnder.class.getDeclaredMethod("updateDeltaMovement", Vec3.class, Vec3.class, Vec3.class);
		updateMovement.setAccessible(true);
		Vec3 origin = new Vec3(33.25, 64, -51.5);
		Vec3 destination = origin.add(0.3, 0, 0.4);
		SimulatedFlight close = simulateTrajectory(origin, destination, updateMovement, FlightOptions.full());
		assertNotNull(close.fit());
		assertNotNull(close.eyeThrow(), "A close target flight must still validate its launch position");
		double expectedBearing = Angles.bearingOf(0.3, 0.4);
		assertTrue(Math.abs(Angles.difference(close.fit().angle, expectedBearing)) < 0.05);
		double floor = close.eyeThrow().sigma(0.0);
		assertTrue(Double.isFinite(floor));
		assertTrue(floor > EyeConfig.DEFAULT_STANDARD_DEVIATION,
				"A close flight has a larger geometric error floor");
		assertTrue(floor < 0.5, "A half-block flight should keep a modest floor: " + floor);
		assertEquals(floor, close.eyeThrow().sigma(EyeConfig.DEFAULT_STANDARD_DEVIATION), 1e-12);
	}

	private static ConcentricRingsStructurePlacement placement() {
		return new ConcentricRingsStructurePlacement(32, 3, 128, HolderSet.direct());
	}

	private static EyeThrow measureTrajectory(Vec3 origin, Vec3 destination, Method updateMovement)
			throws ReflectiveOperationException {
		SimulatedFlight flight = simulateTrajectory(origin, destination, updateMovement, FlightOptions.full());
		assertNotNull(flight.fit(), "Full networked trajectory must yield a line fit");
		Vec3 offset = destination.subtract(origin);
		double expectedBearing = Angles.bearingOf(offset.x, offset.z);
		assertTrue(Math.abs(Angles.difference(flight.fit().angle, expectedBearing)) < 0.05,
				"Full networked trajectory must fit within the default bearing error");
		assertNotNull(flight.eyeThrow(), "The simulated launch position must validate the fitted ray");
		return flight.eyeThrow();
	}

	private static SimulatedFlight simulateTrajectory(Vec3 origin, Vec3 destination, Method updateMovement,
			FlightOptions options) throws ReflectiveOperationException {
		// EyeOfEnder.signalTo uses a point 12 blocks along the bearing and 8 blocks up for distant targets.
		Vec3 offset = destination.subtract(origin);
		double horizontal = offset.horizontalDistance();
		Vec3 flightTarget = horizontal > 12.0
				? origin.add(offset.x / horizontal * 12.0, 8.0, offset.z / horizontal * 12.0)
				: destination;
		Vec3 serverPosition = origin;
		Vec3 serverMovement = Vec3.ZERO;
		VecDeltaCodec serverCodec = new VecDeltaCodec();
		VecDeltaCodec clientCodec = new VecDeltaCodec();
		serverCodec.setBase(origin);
		clientCodec.setBase(origin);
		EyeTracker tracker = new EyeTracker();
		PlayerPath playerPath = new PlayerPath();
		UUID id = UUID.randomUUID();
		List<PendingPosition> pending = new ArrayList<>();
		tracker.usedEye(origin.x, origin.z);
		playerPath.recordUse(origin.x, origin.z);
		for (int tick = 0; tick < options.visibleTicks(); tick++) {
			serverPosition = serverPosition.add(serverMovement);
			serverMovement = (Vec3) updateMovement.invoke(null, serverMovement, serverPosition, flightTarget);
			if (tick % POSITION_UPDATE_INTERVAL == 0) {
				double movedSqr = serverPosition.subtract(serverCodec.getBase()).lengthSqr();
				if (movedSqr >= MIN_POSITION_DELTA_SQR || tick % 60 == 0) {
					if (tick != options.omittedSendTick()) {
						long deltaX = serverCodec.encodeX(serverPosition);
						long deltaY = serverCodec.encodeY(serverPosition);
						long deltaZ = serverCodec.encodeZ(serverPosition);
						Vec3 deliveredMovement = roundTripMovement(serverMovement);
						assertTrue(Double.isFinite(deliveredMovement.x) && Double.isFinite(deliveredMovement.y)
								&& Double.isFinite(deliveredMovement.z), "Motion codec must round-trip");
						serverCodec.setBase(serverPosition);
						if (tick != options.lostPacketTick()) {
							int deliverTick = tick == options.batchedSendTick()
									? tick + POSITION_UPDATE_INTERVAL : tick;
							pending.add(new PendingPosition(deliverTick, deltaX, deltaY, deltaZ));
						}
					}
				}
			}
			for (int i = 0; i < pending.size(); ) {
				PendingPosition packet = pending.get(i);
				if (packet.deliverTick() <= tick) {
					Vec3 decoded = clientCodec.decode(packet.deltaX(), packet.deltaY(), packet.deltaZ());
					clientCodec.setBase(decoded);
					pending.remove(i);
				} else {
					i++;
				}
			}
			playerPath.record(origin.x, origin.z);
			tracker.beginTick();
			Vec3 base = clientCodec.getBase();
			tracker.observe(id, base.x, base.z);
			assertTrue(tracker.endTick().isEmpty(), "Keep tracking while the eye is in flight");
		}
		tracker.beginTick();
		List<EyeTracker.Measurement> completed = tracker.endTick();
		assertEquals(1, completed.size(), "The eye should complete after its observed flight");
		EyeTracker.Measurement measurement = completed.get(0);
		LineFit fit = LineFit.fit(measurement.samples, measurement.playerX, measurement.playerZ);
		EyeThrow eyeThrow = fit == null ? null : EyeSession.anchoredThrow(fit, measurement, playerPath);
		return new SimulatedFlight(measurement, fit, eyeThrow);
	}

	private static Vec3 roundTripMovement(Vec3 movement) {
		ByteBuf buffer = Unpooled.buffer();
		try {
			ClientboundSetEntityMotionPacket.STREAM_CODEC.encode(buffer, new ClientboundSetEntityMotionPacket(1, movement));
			return ClientboundSetEntityMotionPacket.STREAM_CODEC.decode(buffer).movement();
		} finally {
			buffer.release();
		}
	}

	private record PendingPosition(int deliverTick, long deltaX, long deltaY, long deltaZ) {}

	private record FlightOptions(int visibleTicks, int batchedSendTick, int omittedSendTick, int lostPacketTick) {
		static FlightOptions full() {
			return new FlightOptions(EYE_LIFETIME_TICKS, -1, -1, -1);
		}
	}

	private record SimulatedFlight(EyeTracker.Measurement measurement, LineFit fit, EyeThrow eyeThrow) {}
}
