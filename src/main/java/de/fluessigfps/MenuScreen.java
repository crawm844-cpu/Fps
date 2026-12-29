package de.fluessigfps;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

/** Einstellungsmenü (Taste F9). */
final class MenuScreen extends Screen {
	private static final int[] TARGETS = {30, 60, 90, 120, 144, 165, 240};
	private static final int[] MIN_DISTANCES = {2, 5, 8, 10, 12};

	private final FluessigFps mod;

	MenuScreen(FluessigFps mod) {
		super(Component.literal("FluessigFPS"));
		this.mod = mod;
	}

	@Override
	protected void init() {
		button(0, "Mod: " + (mod.enabled ? "AN" : "AUS"),
				() -> apply(!mod.enabled, mod.targetFps, mod.minRender));
		button(1, "Ziel: " + mod.targetFps + " FPS",
				() -> apply(mod.enabled, next(TARGETS, mod.targetFps), mod.minRender));
		button(2, "Kleinste Sichtweite: " + mod.minRender,
				() -> apply(mod.enabled, mod.targetFps, next(MIN_DISTANCES, mod.minRender)));
		button(3, "Fertig", this::onClose);
	}

	private void button(int row, String text, Runnable action) {
		addRenderableWidget(Button.builder(Component.literal(text), b -> action.run())
				.bounds(width / 2 - 100, height / 4 + row * 24, 200, 20)
				.build());
	}

	private void apply(boolean enabled, int target, int minRender) {
		mod.change(minecraft, enabled, target, minRender);
		rebuildWidgets();
	}

	/** Nächstgrößerer Wert, am Ende wieder von vorn. */
	private static int next(int[] values, int current) {
		for (int value : values) {
			if (value > current) return value;
		}
		return values[0];
	}

	@Override
	public void render(GuiGraphics graphics, int mouseX, int mouseY, float delta) {
		super.render(graphics, mouseX, mouseY, delta);
		graphics.drawCenteredString(font, title, width / 2, height / 4 - 24, 0xFFFFFFFF);
		int limit = minecraft.options.framerateLimit().get();
		String hint = "Minecraft-Limit: " + (limit >= 260 ? "unbegrenzt" : limit + " FPS")
				+ (minecraft.options.enableVsync().get() ? ", VSync an" : "");
		graphics.drawCenteredString(font, hint, width / 2, height / 4 + 104, 0xFFAAAAAA);
	}
}
