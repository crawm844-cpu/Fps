package de.fluessigfps;

/** Entscheidet einmal pro Sekunde, wie stark die Grafik reduziert wird. Ohne Minecraft-Code, damit testbar. */
public final class Governor {
	private static final int LOWER_AFTER = 5;    // Sekunden unter dem Ziel
	private static final int RAISE_AFTER = 20;   // Sekunden mit Reserve
	private static final int COOLDOWN = 8;       // Pause nach Änderungen (Chunks laden neu)
	private static final int MAX_RAISE_AFTER = 300;

	private int level;
	private int below;
	private int above;
	private int cooldown;
	private int raiseAfter = RAISE_AFTER;
	private int sinceRaise = Integer.MAX_VALUE / 2;

	public int level() { return level; }

	public void reset() {
		level = 0;
		below = above = cooldown = 0;
		raiseAfter = RAISE_AFTER;
		sinceRaise = Integer.MAX_VALUE / 2;
	}

	/** Nach Pausen/Menüs: alte Messungen verwerfen. */
	public void interrupt(int seconds) {
		below = above = 0;
		cooldown = Math.max(cooldown, seconds);
	}

	/** @param cap FPS-Limit (Integer.MAX_VALUE = keins). Gibt true zurück, wenn sich die Stufe ändert. */
	public boolean sample(int fps, int target, int cap, boolean vsync, int maxLevel) {
		sinceRaise++;
		if (level > maxLevel) level = maxLevel;
		if (cooldown > 0) {
			cooldown--;
			return false;
		}
		int goal = Math.min(target, cap);
		double headroom = vsync ? goal * 0.97 : Math.min(goal * 1.2, cap * 0.95);
		below = fps < goal * 0.9 ? below + 1 : 0;
		above = fps >= headroom ? above + 1 : 0;

		if (below >= LOWER_AFTER && level < maxLevel) {
			// Kurz nach dem Hochstellen wieder zu langsam: nächstes Mal länger warten.
			if (sinceRaise < 60) raiseAfter = Math.min(raiseAfter * 2, MAX_RAISE_AFTER);
			level++;
		} else if (above >= raiseAfter && level > 0) {
			level--;
			sinceRaise = 0;
		} else {
			return false;
		}
		below = above = 0;
		cooldown = COOLDOWN;
		return true;
	}

	// Stufen: zuerst Entity-Entfernung (billig zu ändern), danach Sichtweite.

	static int entitySteps(double maxEntity) {
		return Math.max(0, (int) Math.round((maxEntity - 0.5) / 0.25));
	}

	public static int maxLevel(int maxRender, double maxEntity, int minRender) {
		return entitySteps(maxEntity) + (Math.max(0, maxRender - minRender) + 1) / 2;
	}

	public static double entityAt(int level, double maxEntity) {
		return maxEntity - 0.25 * Math.min(level, entitySteps(maxEntity));
	}

	public static int renderAt(int level, int maxRender, double maxEntity, int minRender) {
		int steps = Math.max(0, level - entitySteps(maxEntity));
		return Math.max(Math.min(minRender, maxRender), maxRender - 2 * steps);
	}
}
