package dev.fpvdrone.client;

import java.util.ArrayList;
import java.util.List;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import dev.fpvdrone.FpvDrone;
import dev.fpvdrone.entity.DroneEntity;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.Identifier;
import org.joml.Quaternionf;

/**
 * Draws the drone as a small blocky quadcopter, tilted the way it flies. Its parts are plain colored boxes, in
 * the same palette as the mod's item icons. The front propellers are orange and the back ones cyan, so the
 * drone's facing can be read from afar, like real pilots do.
 */
public class DroneRenderer extends EntityRenderer<DroneEntity, DroneRenderer.State> {
	private static final Identifier WHITE = FpvDrone.id("textures/entity/white.png");
	/** One model unit, in blocks: the drone is 24 units across its propellers. */
	private static final float P = 1 / 46f;
	/** Propeller turn per tick, in degrees, while flying. */
	private static final float SPIN = 137;

	// The shared palette of the mod's items.
	private static final int CARBON = 0xFF2A2D35;
	private static final int DARK = 0xFF3B3F4A;
	private static final int MID = 0xFF565B69;
	private static final int LIGHT = 0xFF7C8292;
	private static final int PALE = 0xFFA9AFBD;
	private static final int CYAN = 0xFF3CCBE3;
	private static final int CYAN_DARK = 0xFF1E8FA8;
	private static final int ORANGE = 0xFFE8762B;
	private static final int ORANGE_DARK = 0xFFB5521C;

	/** Motor positions, x and z; forward is -z. */
	private static final float[][] MOTORS = {{-7, -7}, {7, -7}, {-7, 7}, {7, 7}};

	private static final List<Box> FRAME = new ArrayList<>();

	static {
		// Body: carbon bottom plate, electronics stack, battery with a strap on top.
		FRAME.add(new Box(-3, -2, -6, 3, -1, 6, CARBON));
		FRAME.add(new Box(-2.5f, -1, -4, 2.5f, 1, 4, DARK));
		FRAME.add(new Box(-2.5f, 1, -3, 2.5f, 4, 4, MID));
		FRAME.add(new Box(-2.7f, 0.9f, 0, 2.7f, 4.2f, 1.2f, ORANGE));
		// Camera at the front, between two orange side plates, with a cyan lens.
		FRAME.add(new Box(-1.75f, -1, -7.5f, 1.75f, 2, -4.5f, CARBON));
		FRAME.add(new Box(-1, -0.25f, -7.9f, 1, 1.25f, -7.5f, CYAN));
		FRAME.add(new Box(-2.25f, -1.25f, -7.25f, -1.75f, 2.25f, -4.5f, ORANGE));
		FRAME.add(new Box(1.75f, -1.25f, -7.25f, 2.25f, 2.25f, -4.5f, ORANGE));
		// Antenna sticking out the back.
		FRAME.add(new Box(-0.3f, 1.5f, 4, 0.3f, 2.1f, 8, PALE));
		FRAME.add(new Box(-0.5f, 1.3f, 7.6f, 0.5f, 2.3f, 8.5f, ORANGE));
		for (float[] motor : MOTORS) {
			float x = motor[0];
			float z = motor[1];
			// Arm from the middle out to the motor, turned 45° towards it.
			float length = (float) Math.hypot(x, z);
			float yaw = (float) Math.toDegrees(Math.atan2(-z, x));
			FRAME.add(new Box(0, -2, -1, length, -1, 1, CARBON).turned(yaw, 0, 0));
			// Motor: gray bell with an orange cap and a pale shaft.
			FRAME.add(new Box(x - 1.5f, -1.5f, z - 1.5f, x + 1.5f, 1.5f, z + 1.5f, LIGHT));
			FRAME.add(new Box(x - 1.2f, 1.5f, z - 1.2f, x + 1.2f, 2, z + 1.2f, ORANGE_DARK));
			FRAME.add(new Box(x - 0.3f, 2, z - 0.3f, x + 0.3f, 2.6f, z + 0.3f, PALE));
		}
	}

	public DroneRenderer(EntityRendererProvider.Context context) {
		super(context);
		shadowRadius = 0.22f;
	}

	@Override
	public State createRenderState() {
		return new State();
	}

	@Override
	public void extractRenderState(DroneEntity drone, State state, float partialTick) {
		super.extractRenderState(drone, state, partialTick);
		state.orientation = drone.orientation(partialTick);
		state.flying = drone.hasPilot();
	}

	@Override
	public void submit(State state, PoseStack poseStack, SubmitNodeCollector collector, CameraRenderState camera) {
		poseStack.pushPose();
		poseStack.translate(0, 2 * P, 0);
		poseStack.rotate(state.orientation);
		poseStack.scale(P, P, P);
		int light = state.lightCoords;
		float spin = state.flying ? state.ageInTicks * SPIN : 0;
		collector.submitCustomGeometry(poseStack, RenderTypes.entitySolid(WHITE), (pose, vertices) -> {
			for (Box box : FRAME) {
				box.emit(pose, vertices, light);
			}
			for (int i = 0; i < MOTORS.length; i++) {
				float x = MOTORS[i][0];
				float z = MOTORS[i][1];
				boolean front = z < 0;
				// Diagonal motors spin the same way, neighbours the opposite way.
				float turn = (i == 0 || i == 3 ? spin : -spin) + 45 * i;
				int blade = front ? ORANGE : CYAN;
				new Box(x - 5, 2.2f, z - 0.6f, x + 5, 2.55f, z + 0.6f, blade).turned(turn, x, z).emit(pose, vertices, light);
				new Box(x - 0.8f, 2.1f, z - 0.8f, x + 0.8f, 2.7f, z + 0.8f, front ? ORANGE_DARK : CYAN_DARK)
						.emit(pose, vertices, light);
			}
		});
		poseStack.popPose();
		super.submit(state, poseStack, collector, camera);
	}

	/** A colored box in model units, optionally turned about the vertical line through (pivotX, pivotZ). */
	private record Box(float x0, float y0, float z0, float x1, float y1, float z1, int color,
			float yaw, float pivotX, float pivotZ) {
		Box(float x0, float y0, float z0, float x1, float y1, float z1, int color) {
			this(x0, y0, z0, x1, y1, z1, color, 0, 0, 0);
		}

		Box turned(float degrees, float aroundX, float aroundZ) {
			return new Box(x0, y0, z0, x1, y1, z1, color, degrees, aroundX, aroundZ);
		}

		void emit(PoseStack.Pose pose, VertexConsumer vertices, int light) {
			float cos = (float) Math.cos(Math.toRadians(yaw));
			float sin = (float) Math.sin(Math.toRadians(yaw));
			Quad quad = new Quad(pose, vertices, color, light, cos, sin, pivotX, pivotZ);
			quad.add(x0, y0, z1, x1, y0, z1, x1, y1, z1, x0, y1, z1, 0, 0, 1);
			quad.add(x1, y0, z0, x0, y0, z0, x0, y1, z0, x1, y1, z0, 0, 0, -1);
			quad.add(x1, y0, z1, x1, y0, z0, x1, y1, z0, x1, y1, z1, 1, 0, 0);
			quad.add(x0, y0, z0, x0, y0, z1, x0, y1, z1, x0, y1, z0, -1, 0, 0);
			quad.add(x0, y1, z1, x1, y1, z1, x1, y1, z0, x0, y1, z0, 0, 1, 0);
			quad.add(x0, y0, z0, x1, y0, z0, x1, y0, z1, x0, y0, z1, 0, -1, 0);
		}
	}

	/** Writes four-cornered faces, corners counter-clockwise as seen from outside, turned about a pivot. */
	private record Quad(PoseStack.Pose pose, VertexConsumer vertices, int color, int light,
			float cos, float sin, float pivotX, float pivotZ) {
		void add(float ax, float ay, float az, float bx, float by, float bz, float cx, float cy, float cz,
				float dx, float dy, float dz, float nx, float ny, float nz) {
			float normalX = nx * cos + nz * sin;
			float normalZ = -nx * sin + nz * cos;
			corner(ax, ay, az, 0, 0, normalX, ny, normalZ);
			corner(bx, by, bz, 1, 0, normalX, ny, normalZ);
			corner(cx, cy, cz, 1, 1, normalX, ny, normalZ);
			corner(dx, dy, dz, 0, 1, normalX, ny, normalZ);
		}

		private void corner(float x, float y, float z, float u, float v, float nx, float ny, float nz) {
			float dx = x - pivotX;
			float dz = z - pivotZ;
			float turnedX = pivotX + dx * cos + dz * sin;
			float turnedZ = pivotZ - dx * sin + dz * cos;
			vertices.addVertex(pose, turnedX, y, turnedZ).setColor(color).setUv(u, v)
					.setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(pose, nx, ny, nz);
		}
	}

	public static class State extends EntityRenderState {
		private Quaternionf orientation = new Quaternionf();
		private boolean flying;
	}
}
