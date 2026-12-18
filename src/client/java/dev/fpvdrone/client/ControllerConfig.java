package dev.fpvdrone.client;

import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.nio.file.Files;
import java.nio.file.Path;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonParseException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** Keeps the calibrated stick layout in the config folder. */
public final class ControllerConfig {
	private static final Logger LOGGER = LoggerFactory.getLogger("fpvdrone/controller");
	private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();

	private final Path file;
	private StickMapping mapping;

	public ControllerConfig(Path file) {
		this.file = file;
		load();
	}

	/** The saved layout, or null if this controller has not been calibrated. */
	public StickMapping mappingFor(ControllerInput controller) {
		return mapping != null && mapping.fits(controller) ? mapping : null;
	}

	public void save(StickMapping newMapping) {
		mapping = newMapping;
		LOGGER.info("Calibrated: {}", newMapping);
		try {
			Files.createDirectories(file.getParent());
			try (Writer writer = Files.newBufferedWriter(file)) {
				GSON.toJson(newMapping, writer);
			}
		} catch (IOException e) {
			LOGGER.error("Could not save {}", file, e);
		}
	}

	private void load() {
		if (!Files.exists(file)) {
			return;
		}
		try (Reader reader = Files.newBufferedReader(file)) {
			StickMapping loaded = GSON.fromJson(reader, StickMapping.class);
			if (loaded != null && loaded.controller() != null && loaded.throttle() != null
					&& loaded.yaw() != null && loaded.pitch() != null && loaded.roll() != null) {
				mapping = loaded;
			}
		} catch (IOException | JsonParseException e) {
			LOGGER.warn("Ignoring unreadable {}", file, e);
		}
	}
}
