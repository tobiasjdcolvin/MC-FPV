package dev.fpvdrone.client;

import net.minecraft.client.gui.GuiGraphicsExtractor;

/**
 * Draws both sticks as framed squares with a marker, like the display on a real FPV controller,
 * in the flat, pixel-edged style of Minecraft's own interface.
 */
public final class StickDisplay {
	private static final int BACKGROUND = 0x90000000;
	private static final int FRAME_DARK = 0xFF1E1E1E;
	private static final int FRAME_LIGHT = 0xFF8B8B8B;
	private static final int LINE = 0x40FFFFFF;
	private static final int MARKER_EDGE = 0xFF000000;
	private static final int MARKER = 0xFFFFFFFF;

	private StickDisplay() {
	}

	public static int width(int size) {
		return size * 2 + size / 4;
	}

	public static void draw(GuiGraphicsExtractor graphics, StickMapping.Sticks sticks, int x, int y, int size) {
		drawStick(graphics, x, y, size, sticks.yaw(), sticks.throttle() * 2f - 1f);
		drawStick(graphics, x + size + size / 4, y, size, sticks.roll(), sticks.pitch());
	}

	private static void drawStick(GuiGraphicsExtractor graphics, int x, int y, int size, float right, float up) {
		graphics.fill(x, y, x + size, y + size, FRAME_DARK);
		graphics.fill(x + 1, y + 1, x + size - 1, y + size - 1, FRAME_LIGHT);
		graphics.fill(x + 2, y + 2, x + size - 2, y + size - 2, FRAME_DARK);
		graphics.fill(x + 3, y + 3, x + size - 3, y + size - 3, BACKGROUND);

		int middle = size / 2;
		graphics.fill(x + middle, y + 3, x + middle + 1, y + size - 3, LINE);
		graphics.fill(x + 3, y + middle, x + size - 3, y + middle + 1, LINE);

		int reach = middle - 6;
		int markerX = x + middle + Math.round(right * reach);
		int markerY = y + middle - Math.round(up * reach);
		graphics.fill(markerX - 3, markerY - 3, markerX + 4, markerY + 4, MARKER_EDGE);
		graphics.fill(markerX - 2, markerY - 2, markerX + 3, markerY + 3, MARKER);
	}
}
