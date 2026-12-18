package dev.fpvdrone.client;

import java.util.HashSet;
import java.util.Set;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import dev.fpvdrone.entity.HoopEntity;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import java.util.List;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.Identifier;
import net.minecraft.util.ARGB;

/** Draws a hoop as a ring of small wool cubes, striped in its color and white. */
public class HoopRenderer extends EntityRenderer<HoopEntity, HoopRenderer.State> {
	private static final Identifier WHITE_WOOL = Identifier.withDefaultNamespace("textures/block/white_wool.png");
	private static final int FLASH_TINT = 0xFF6CFF7A;

	public HoopRenderer(EntityRendererProvider.Context context) {
		super(context);
	}

	@Override
	public State createRenderState() {
		return new State();
	}

	@Override
	public void extractRenderState(HoopEntity hoop, State state, float partialTick) {
		super.extractRenderState(hoop, state, partialTick);
		state.size = hoop.size();
		state.yRot = hoop.getYRot();
		state.flash = hoop.flashAmount(partialTick);
		state.color = hoop.color();
		state.coloredCubes.clear();
		for (HoopEntity.Cube cube : state.size.cubes()) {
			if (cube.colored()) {
				state.coloredCubes.add(cube);
			}
		}
	}

	@Override
	public void submit(State state, PoseStack poseStack, SubmitNodeCollector collector, CameraRenderState camera) {
		HoopEntity.Size size = state.size;
		int tint = ARGB.srgbLerp(state.flash, 0xFFFFFFFF, FLASH_TINT);
		int light = state.lightCoords;
		Identifier colored = Identifier.withDefaultNamespace("textures/block/" + state.color + "_wool.png");

		poseStack.pushPose();
		poseStack.translate(0, size.centerHeight(), 0);
		poseStack.rotate(Axis.YP.rotationDegrees(-state.yRot));
		collector.submitCustomGeometry(poseStack, RenderTypes.entitySolid(colored),
				(pose, vertices) -> cubes(pose, vertices, state, true, tint, light));
		collector.submitCustomGeometry(poseStack, RenderTypes.entitySolid(WHITE_WOOL),
				(pose, vertices) -> cubes(pose, vertices, state, false, tint, light));
		poseStack.popPose();
		super.submit(state, poseStack, collector, camera);
	}

	/** The colored or the white cubes. Faces between two cubes are left out. */
	private static void cubes(PoseStack.Pose pose, VertexConsumer vertices, State state, boolean colored,
			int tint, int light) {
		HoopEntity.Size size = state.size;
		float edge = (float) size.cube;
		int perBlock = (int) Math.round(1 / size.cube);
		Face face = new Face(pose, vertices, tint, light);
		for (HoopEntity.Cube cube : size.cubes()) {
			if (state.coloredCubes.contains(cube) != colored) {
				continue;
			}
			float x0 = cube.x() * edge;
			float y0 = cube.y() * edge;
			float x1 = x0 + edge;
			float y1 = y0 + edge;
			float z0 = -edge / 2;
			float z1 = edge / 2;
			// Each cube shows its own patch of the texture, so the wool pattern runs on across cubes.
			float u0 = Math.floorMod(cube.x(), perBlock) * edge;
			float v0 = 1 - Math.floorMod(cube.y(), perBlock) * edge - edge;
			float u1 = u0 + edge;
			float v1 = v0 + edge;

			face.quad(x0, y0, z1, x1, y0, z1, x1, y1, z1, x0, y1, z1, 0, 0, 1, u0, v1, u1, v0);
			face.quad(x1, y0, z0, x0, y0, z0, x0, y1, z0, x1, y1, z0, 0, 0, -1, u0, v1, u1, v0);
			if (!size.has(cube.x() + 1, cube.y())) {
				face.quad(x1, y0, z1, x1, y0, z0, x1, y1, z0, x1, y1, z1, 1, 0, 0, u0, v1, u0 + edge, v0);
			}
			if (!size.has(cube.x() - 1, cube.y())) {
				face.quad(x0, y0, z0, x0, y0, z1, x0, y1, z1, x0, y1, z0, -1, 0, 0, u0, v1, u0 + edge, v0);
			}
			if (!size.has(cube.x(), cube.y() + 1)) {
				face.quad(x0, y1, z1, x1, y1, z1, x1, y1, z0, x0, y1, z0, 0, 1, 0, u0, v0, u1, v0 + edge);
			}
			if (!size.has(cube.x(), cube.y() - 1)) {
				face.quad(x0, y0, z0, x1, y0, z0, x1, y0, z1, x0, y0, z1, 0, -1, 0, u0, v0, u1, v0 + edge);
			}
		}
	}

	/** Writes four-cornered faces, corners given counter-clockwise as seen from outside. */
	private record Face(PoseStack.Pose pose, VertexConsumer vertices, int tint, int light) {
		void quad(float ax, float ay, float az, float bx, float by, float bz, float cx, float cy, float cz,
				float dx, float dy, float dz, float nx, float ny, float nz, float uLow, float vLow, float uHigh, float vHigh) {
			corner(ax, ay, az, uLow, vLow, nx, ny, nz);
			corner(bx, by, bz, uHigh, vLow, nx, ny, nz);
			corner(cx, cy, cz, uHigh, vHigh, nx, ny, nz);
			corner(dx, dy, dz, uLow, vHigh, nx, ny, nz);
		}

		private void corner(float x, float y, float z, float u, float v, float nx, float ny, float nz) {
			vertices.addVertex(pose, x, y, z).setColor(tint).setUv(u, v).setOverlay(OverlayTexture.NO_OVERLAY)
					.setLight(light).setNormal(pose, nx, ny, nz);
		}
	}

	/** Course hoops show their number; the first is both start and finish. */
	@Override
	protected boolean shouldShowName(HoopEntity hoop, double distanceSquared) {
		return Course.indexOf(hoop) >= 0;
	}

	@Override
	protected Component getNameTag(HoopEntity hoop) {
		List<HoopEntity> course = Course.hoops();
		int index = course.indexOf(hoop);
		MutableComponent label;
		if (index == 0 && course.size() > 1) {
			label = Component.translatable("fpvdrone.course.start_finish");
		} else {
			label = Component.literal(String.valueOf(index + 1));
		}
		DronePilot pilot = DronePilot.flying();
		if (pilot != null && pilot.timer().running() && pilot.timer().next() == index) {
			return Component.literal("\u25B6 ").append(label).withStyle(ChatFormatting.YELLOW);
		}
		return label;
	}

	public static class State extends EntityRenderState {
		private HoopEntity.Size size = HoopEntity.Size.MEDIUM;
		private float yRot;
		private float flash;
		private String color = "orange";
		private final Set<HoopEntity.Cube> coloredCubes = new HashSet<>();
	}
}
