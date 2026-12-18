package dev.fpvdrone.client;

import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElement;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;

/** The flight display, shown while looking through the drone's camera. */
public final class FlightHud implements HudElement {
	// Minecraft's own text colors.
	private static final int GRAY = 0xFFAAAAAA;
	private static final int YELLOW = 0xFFFFFF55;
	private static final int WHITE = 0xFFFFFFFF;
	private static final int GREEN = 0xFF55FF55;
	private static final int RED = 0xFFFF5555;
	private static final int MARGIN = 6;
	private static final int STICK_SIZE = 40;
	private static final int SIGNAL_BARS = 5;
	/** The server list's connection icon, drawn at twice its size. */
	private static final int SIGNAL_WIDTH = 20;
	private static final int SIGNAL_HEIGHT = 16;
	/** Softens the icon's bright green. */
	private static final int SIGNAL_TINT = 0xFFA8B8A8;
	private static final float HEALTH_FULL_HUE = 127 / 360f;
	private static final float HEALTH_BRIGHTNESS = 0xB8 / 255f;
	private static final double WEAK_SIGNAL = 0.2;
	/** The race text at the top is drawn at this size. */
	private static final float TIMER_SCALE = 0.75f;
	private static final int LINE = 10;
	private static final double RECORD_SECONDS = 2.8;

	private final DronePilot pilot;

	public FlightHud(DronePilot pilot) {
		this.pilot = pilot;
	}

	@Override
	public void extractRenderState(GuiGraphicsExtractor graphics, DeltaTracker deltaTracker) {
		if (!pilot.isFlying()) {
			return;
		}

		Minecraft minecraft = Minecraft.getInstance();
		Font font = minecraft.font;
		DroneFlight flight = pilot.flight();
		int width = graphics.guiWidth();
		int height = graphics.guiHeight();

		drawTimer(graphics, font, width / 2, MARGIN);
		drawRecord(graphics, font, width / 2, height / 4);
		drawSignal(graphics, width - MARGIN, MARGIN);
		drawHealth(graphics, width - MARGIN, MARGIN + SIGNAL_HEIGHT + 2);

		StickDisplay.draw(graphics, pilot.liveSticks(), MARGIN, height - MARGIN - STICK_SIZE, STICK_SIZE);

		int messageY = height / 2 + 30;
		if (!pilot.hasController()) {
			graphics.centeredText(font, Component.translatable("fpvdrone.flight.controller_lost"), width / 2, messageY, RED);
		} else if (!flight.motorsOn()) {
			graphics.centeredText(font, Component.translatable("fpvdrone.flight.start_motors"), width / 2, messageY, YELLOW);
		} else if (pilot.signal() < WEAK_SIGNAL) {
			graphics.centeredText(font, Component.translatable("fpvdrone.flight.weak_signal"), width / 2, messageY, RED);
		}
	}

	/** The course time while running, then the result for a few seconds. Drawn smaller than normal text. */
	private void drawTimer(GuiGraphicsExtractor graphics, Font font, int middle, int top) {
		CourseTimer timer = pilot.timer();
		graphics.pose().pushMatrix();
		graphics.pose().translate(middle, top);
		graphics.pose().scale(TIMER_SCALE);
		if (timer.running()) {
			graphics.centeredText(font, Component.translatable("fpvdrone.course.time", seconds(timer.seconds())), 0, 0, WHITE);
			Component next = timer.expectsFinish()
					? Component.translatable("fpvdrone.course.next_finish")
					: Component.translatable("fpvdrone.course.next", timer.next() + 1, timer.total());
			graphics.centeredText(font, next, 0, LINE, GRAY);
			if (timer.lap() > 1) {
				// Endless laps: the lap number and how the last one went.
				Component last = Component.translatable("fpvdrone.course.endless_lap", timer.lap(),
						seconds(timer.lastTime()), seconds(timer.bestTime()));
				graphics.centeredText(font, last, 0, 2 * LINE, timer.lastWasBest() ? YELLOW : GRAY);
			}
		} else if (timer.showingResult()) {
			graphics.centeredText(font, Component.translatable("fpvdrone.course.finished", seconds(timer.lastTime())),
					0, 0, GREEN);
			if (!timer.lastWasBest()) {
				// A new best gets the big banner instead.
				graphics.centeredText(font, Component.translatable("fpvdrone.course.best", seconds(timer.bestTime())),
						0, LINE, GRAY);
			}
		}
		graphics.pose().popMatrix();
	}

	/** A beaten record: a big golden NEW BEST that pops in and flashes, and by how much it was beaten. */
	private void drawRecord(GuiGraphicsExtractor graphics, Font font, int middle, int y) {
		CourseTimer timer = pilot.timer();
		double t = timer.secondsSinceFinish();
		if (!timer.lastWasBest() || t > RECORD_SECONDS) {
			return;
		}
		// Pops in a little too big, settles, then fades out at the end.
		float pop = (float) (1 + 0.4 * Math.exp(-t * 7) * Math.cos(t * 18));
		float fade = (float) Math.clamp((RECORD_SECONDS - t) / 0.6, 0, 1);
		int alpha = Math.max(8, Math.round(fade * 255)) << 24;
		int color = (t < 1.2 && (int) (t * 8) % 2 == 1 ? 0xFFFFFF : 0xFFD700) | alpha;
		graphics.pose().pushMatrix();
		graphics.pose().translate(middle, y);
		graphics.pose().scale(1.75f * pop);
		graphics.centeredText(font, Component.translatable("fpvdrone.course.record"), 0, -4, color);
		graphics.pose().popMatrix();
		Component detail = timer.lastBeatRecord()
				? Component.translatable("fpvdrone.course.record_by", seconds(timer.lastImprovement()))
				: Component.translatable("fpvdrone.course.first_record", seconds(timer.lastTime()));
		graphics.centeredText(font, detail, middle, y + 13, 0x55FF55 | alpha);
	}

	private static String seconds(double seconds) {
		return String.format("%.2f", seconds);
	}

	/** The drone's durability, drawn like an item's durability bar, under the signal icon. */
	private void drawHealth(GuiGraphicsExtractor graphics, int right, int top) {
		float health = Math.clamp(pilot.health(), 0f, 1f);
		int left = right - SIGNAL_WIDTH;
		graphics.fill(left, top, right, top + 3, 0xFF000000);
		// Starts at the signal icon's green (#00B815) and goes through yellow to red at the same brightness.
		int color = Mth.hsvToRgb(health * HEALTH_FULL_HUE, 1f, HEALTH_BRIGHTNESS) | 0xFF000000;
		graphics.fill(left, top, left + Math.round(SIGNAL_WIDTH * health), top + 2, color);
	}

	/** Signal strength, shown with the connection icon from the server list. */
	private void drawSignal(GuiGraphicsExtractor graphics, int right, int top) {
		int bars = Math.clamp((int) Math.ceil(pilot.signal() * SIGNAL_BARS), 1, SIGNAL_BARS);
		graphics.blitSprite(RenderPipelines.GUI_TEXTURED, Identifier.withDefaultNamespace("icon/ping_" + bars),
				right - SIGNAL_WIDTH, top, SIGNAL_WIDTH, SIGNAL_HEIGHT, SIGNAL_TINT);
	}
}
