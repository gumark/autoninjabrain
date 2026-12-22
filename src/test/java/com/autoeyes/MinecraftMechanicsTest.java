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
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

/** Checks the measurement pipeline against the configured game's movement and packet codecs. */
class MinecraftMechanicsTest {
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
				StrongholdSolver.Result result = StrongholdSolver.solve(List.of(first, second), 0.05);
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
		StrongholdSolver.Result result = StrongholdSolver.solve(List.of(first, second), 0.05);
		assertNotNull(result);
		assertTrue(result.best.probability < EyeConfig.DEFAULT_CONFIDENCE / 100.0);
	}

	private static ConcentricRingsStructurePlacement placement() {
		return new ConcentricRingsStructurePlacement(32, 3, 128, HolderSet.direct());
	}

	private static EyeThrow measureTrajectory(Vec3 origin, Vec3 destination, Method updateMovement)
			throws ReflectiveOperationException {
		// EyeOfEnder.signalTo uses a point 12 blocks along the bearing and 8 blocks up for distant targets.
		Vec3 offset = destination.subtract(origin);
		Vec3 flightTarget = origin.add(offset.x / offset.horizontalDistance() * 12, 8,
				offset.z / offset.horizontalDistance() * 12);
		Vec3 serverPosition = origin;
		Vec3 serverMovement = Vec3.ZERO;
		Vec3 clientPosition = origin;
		Vec3 clientMovement = Vec3.ZERO;
		VecDeltaCodec serverCodec = new VecDeltaCodec();
		VecDeltaCodec clientCodec = new VecDeltaCodec();
		serverCodec.setBase(origin);
		clientCodec.setBase(origin);
		EyeTracker tracker = new EyeTracker();
		PlayerPath playerPath = new PlayerPath();
		UUID id = UUID.randomUUID();
		for (int tick = 0; tick < 80; tick++) {
			serverPosition = serverPosition.add(serverMovement);
			serverMovement = (Vec3) updateMovement.invoke(null, serverMovement, serverPosition, flightTarget);
			// Vanilla eyes send movement/position updates every four server ticks; clients extrapolate between them.
			if (tick % 4 == 0) {
				clientMovement = roundTripMovement(serverMovement);
				clientPosition = clientCodec.decode(serverCodec.encodeX(serverPosition),
						serverCodec.encodeY(serverPosition), serverCodec.encodeZ(serverPosition));
				serverCodec.setBase(serverPosition);
				clientCodec.setBase(clientPosition);
			}
			clientPosition = clientPosition.add(clientMovement);
			playerPath.record(origin.x, origin.z);
			tracker.beginTick();
			tracker.observe(id, clientPosition.x, clientPosition.z, origin.x, origin.z);
			assertTrue(tracker.endTick().isEmpty(), "Keep tracking while the eye is in flight");
		}
		tracker.beginTick();
		List<EyeTracker.Measurement> completed = tracker.endTick();
		assertEquals(1, completed.size(), "The eye should complete after its full simulated flight");
		EyeTracker.Measurement measured = completed.get(0);
		LineFit fit = LineFit.fit(measured.samples);
		assertNotNull(fit);
		double expectedBearing = Angles.bearingOf(offset.x, offset.z);
		assertTrue(Math.abs(Angles.difference(fit.angle, expectedBearing)) < 0.05,
				"Full networked trajectory must fit within the default bearing error");
		EyeThrow eyeThrow = EyeSession.anchoredThrow(fit, measured, playerPath);
		assertNotNull(eyeThrow, "The simulated launch position must validate the fitted ray");
		return eyeThrow;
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
}
