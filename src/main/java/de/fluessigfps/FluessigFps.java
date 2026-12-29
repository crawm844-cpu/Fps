package de.fluessigfps;

import com.mojang.blaze3d.platform.InputConstants;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLifecycleEvents;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Options;
import net.minecraft.network.chat.Component;
import org.lwjgl.glfw.GLFW;

import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Properties;

public final class FluessigFps implements ClientModInitializer {
	private final Governor governor = new Governor();
	private final Path file = FabricLoader.getInstance().getConfigDir().resolve("fluessigfps.properties");
	private final Properties config = new Properties();

	private KeyMapping toggle;
	private boolean enabled = true;
	private int targetFps = 60;
	private int minRender = 5;
	private int ticks;

	// Eigene Einstellungen des Spielers (Obergrenze) und was die Mod zuletzt gesetzt hat.
	private boolean active;
	private int userRender, setRender;
	private double userEntity, setEntity;

	@Override
	public void onInitializeClient() {
		load();
		toggle = KeyBindingHelper.registerKeyBinding(new KeyMapping(
				"key.fluessigfps.toggle", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_F8, KeyMapping.Category.MISC));
		ClientTickEvents.END_CLIENT_TICK.register(this::tick);
		ClientLifecycleEvents.CLIENT_STARTED.register(this::recover);
		ClientLifecycleEvents.CLIENT_STOPPING.register(this::restore);
	}

	private void tick(Minecraft mc) {
		while (toggle.consumeClick()) {
			enabled = !enabled;
			if (!enabled) restore(mc);
			config.setProperty("enabled", Boolean.toString(enabled));
			save();
			message(mc, "FluessigFPS: " + (enabled ? "an (Ziel " + targetFps + " FPS)" : "aus"));
		}
		if (mc.level == null) {
			restore(mc);
			governor.interrupt(15); // nach dem Weltstart erst warten
			return;
		}
		if (!enabled || ++ticks < 20) return;
		ticks = 0;

		Options options = mc.options;
		int limit = options.framerateLimit().get();
		// Im Menü, im Hintergrund oder bei AFK-Drosselung sind die FPS nicht aussagekräftig.
		if (mc.screen != null || mc.isPaused() || !mc.isWindowActive()
				|| mc.getFramerateLimitTracker().getFramerateLimit() < limit) {
			governor.interrupt(3);
			return;
		}
		track(options);

		int cap = limit >= 260 ? Integer.MAX_VALUE : limit; // 260 = unbegrenzt
		int maxLevel = Governor.maxLevel(userRender, userEntity, minRender);
		if (!governor.sample(mc.getFps(), targetFps, cap, options.enableVsync().get(), maxLevel)) return;

		setRender = Governor.renderAt(governor.level(), userRender, userEntity, minRender);
		setEntity = Governor.entityAt(governor.level(), userEntity);
		remember(); // zuerst sichern, falls das Spiel abstürzt
		options.renderDistance().set(setRender);
		options.entityDistanceScaling().set(setEntity);
		message(mc, "FluessigFPS: Sichtweite " + setRender + ", Entities " + Math.round(setEntity * 100) + "%");
	}

	/** Erkennt, wenn der Spieler selbst etwas ändert: das ist dann die neue Obergrenze. */
	private void track(Options options) {
		int render = options.renderDistance().get();
		double entity = options.entityDistanceScaling().get();
		if (!active) {
			userRender = setRender = render;
			userEntity = setEntity = entity;
			active = true;
			return;
		}
		boolean renderChanged = render != setRender;
		boolean entityChanged = Math.abs(entity - setEntity) > 0.001;
		if (!renderChanged && !entityChanged) return;
		if (renderChanged) userRender = render;
		if (entityChanged) userEntity = entity;
		options.renderDistance().set(userRender);
		options.entityDistanceScaling().set(userEntity);
		setRender = userRender;
		setEntity = userEntity;
		governor.reset();
		forget();
	}

	private void restore(Minecraft mc) {
		if (!active) return;
		// Selbst geänderte Werte nicht überschreiben.
		if (mc.options.renderDistance().get() == setRender) mc.options.renderDistance().set(userRender);
		if (Math.abs(mc.options.entityDistanceScaling().get() - setEntity) < 0.001) {
			mc.options.entityDistanceScaling().set(userEntity);
		}
		mc.options.save();
		active = false;
		governor.reset();
		forget();
	}

	/** Nach einem Absturz die ursprünglichen Einstellungen zurückholen. */
	private void recover(Minecraft mc) {
		String render = config.getProperty("restore_render");
		String entity = config.getProperty("restore_entity");
		if (render == null || entity == null) return;
		try {
			mc.options.renderDistance().set(Integer.parseInt(render));
			mc.options.entityDistanceScaling().set(Double.parseDouble(entity));
			mc.options.save();
		} catch (NumberFormatException ignored) {
			// kaputter Eintrag: verwerfen
		}
		forget();
	}

	private void remember() {
		config.setProperty("restore_render", Integer.toString(userRender));
		config.setProperty("restore_entity", Double.toString(userEntity));
		save();
	}

	private void forget() {
		config.remove("restore_render");
		config.remove("restore_entity");
		save();
	}

	private void load() {
		if (Files.exists(file)) {
			try (Reader in = Files.newBufferedReader(file)) {
				config.load(in);
			} catch (IOException | IllegalArgumentException e) {
				System.err.println("FluessigFPS: Konfiguration nicht lesbar: " + e);
			}
		}
		targetFps = number("target_fps", 60, 20, 240);
		minRender = number("min_render_distance", 5, 2, 32);
		enabled = Boolean.parseBoolean(config.getProperty("enabled", "true"));
		config.setProperty("target_fps", Integer.toString(targetFps));
		config.setProperty("min_render_distance", Integer.toString(minRender));
		save();
	}

	private int number(String key, int fallback, int min, int max) {
		try {
			int value = Integer.parseInt(config.getProperty(key, "").trim());
			return Math.max(min, Math.min(max, value));
		} catch (NumberFormatException e) {
			return fallback;
		}
	}

	private void save() {
		try (Writer out = Files.newBufferedWriter(file)) {
			config.store(out, "FluessigFPS");
		} catch (IOException e) {
			System.err.println("FluessigFPS: Konfiguration nicht gespeichert: " + e);
		}
	}

	private static void message(Minecraft mc, String text) {
		if (mc.player != null) mc.player.displayClientMessage(Component.literal(text), true);
	}
}
