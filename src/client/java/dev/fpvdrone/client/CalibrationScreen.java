package dev.fpvdrone.client;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

/** Walks the player through pushing each stick, then shows the result to confirm. */
public final class CalibrationScreen extends Screen {
	private static final int WHITE = 0xFFFFFFFF;
	private static final int GRAY = 0xFFAAAAAA;
	private static final int YELLOW = 0xFFFFD75E;
	private static final int GREEN = 0xFF7CE38B;
	private static final int STICK_SIZE = 56;
	private static final int BUTTON_WIDTH = 100;

	private final ControllerInput controller;
	private final ControllerConfig config;
	private StickCalibrator calibrator;
	private StickCalibrator.Step shownStep;
	private boolean shownConnected;

	public CalibrationScreen(ControllerInput controller, ControllerConfig config) {
		super(Component.translatable("fpvdrone.calibration.title"));
		this.controller = controller;
		this.config = config;
		this.calibrator = new StickCalibrator(controller.name());
	}

	@Override
	protected void init() {
		shownStep = calibrator.step();
		shownConnected = controller.isConnected();
		int y = height / 2 + 62;

		if (shownConnected && shownStep == StickCalibrator.Step.REST) {
			addButton("start", width / 2 - BUTTON_WIDTH - 4, y, () -> calibrator.begin(controller.axes()));
			addButton("cancel", width / 2 + 4, y, this::onClose);
		} else if (shownConnected && shownStep == StickCalibrator.Step.DONE) {
			addButton("save", width / 2 - BUTTON_WIDTH - 4, y, () -> {
				config.save(calibrator.result());
				onClose();
			});
			addButton("redo", width / 2 + 4, y, this::restart);
		} else {
			addButton("cancel", (width - BUTTON_WIDTH) / 2, y, this::onClose);
		}
	}

	private void addButton(String name, int x, int y, Runnable action) {
		addRenderableWidget(Button.builder(Component.translatable("fpvdrone.calibration." + name), button -> action.run())
				.bounds(x, y, BUTTON_WIDTH, 20).build());
	}

	private void restart() {
		calibrator = new StickCalibrator(controller.name());
	}

	@Override
	public void tick() {
		if (controller.isConnected() != shownConnected) {
			restart();
		} else if (shownConnected) {
			calibrator.update(controller.axes());
		}
		if (calibrator.step() != shownStep || controller.isConnected() != shownConnected) {
			rebuildWidgets();
		}
	}

	@Override
	public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
		super.extractRenderState(graphics, mouseX, mouseY, partialTick);
		int top = height / 2 - 80;
		graphics.centeredText(font, title, width / 2, top, WHITE);

		if (!controller.isConnected()) {
			centered(graphics, "disconnected", top + 40, YELLOW);
			return;
		}

		switch (calibrator.step()) {
			case REST -> {
				if (calibrator.throttleWasNotDown()) {
					centered(graphics, "throttle_not_down", top + 24, YELLOW);
				}
				centered(graphics, "rest1", top + 48, WHITE);
				centered(graphics, "rest2", top + 62, WHITE);
				centered(graphics, "rest3", top + 84, GRAY);
			}
			case DONE -> {
				centered(graphics, "done", top + 20, GREEN);
				centered(graphics, "check", top + 34, GRAY);
				StickDisplay.draw(graphics, calibrator.result().read(controller),
						(width - StickDisplay.width(STICK_SIZE)) / 2, top + 60, STICK_SIZE);
			}
			default -> {
				String name = calibrator.step().name().toLowerCase(java.util.Locale.ROOT);
				graphics.centeredText(font, Component.translatable("fpvdrone.calibration.progress",
						calibrator.step().ordinal(), 4), width / 2, top + 24, GRAY);
				if (calibrator.waitingForRelease()) {
					centered(graphics, "got_it", top + 52, GREEN);
					centered(graphics, "let_go", top + 68, WHITE);
				} else {
					centered(graphics, name, top + 52, WHITE);
					centered(graphics, "hold", top + 68, GRAY);
				}
			}
		}
	}

	private void centered(GuiGraphicsExtractor graphics, String key, int y, int color) {
		graphics.centeredText(font, Component.translatable("fpvdrone.calibration." + key), width / 2, y, color);
	}
}
