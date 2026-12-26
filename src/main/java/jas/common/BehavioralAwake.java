package jas.common;

import java.lang.reflect.Field;
import java.lang.reflect.Method;

import net.minecraft.entity.Entity;
import cpw.mods.fml.common.Loader;

/**
 * Whether Behavioral counts a mob as awake, near enough to players to act, or asleep farther off. Reached by
 * reflection, so Just Another Spawner runs without Behavioral; without it every mob counts as awake.
 */
public final class BehavioralAwake {

	private static Method awake;
	/** Behavioral's switch for its levels of detail, and the range within which a mob is awake, blocks. */
	private static Field enabled, farRange;
	private static boolean resolved;

	private BehavioralAwake() {
	}

	private static void resolve() {
		if (resolved) {
			return;
		}
		resolved = true;
		if (!Loader.isModLoaded("behavioral")) {
			return;
		}
		Class<?> detail;
		try {
			detail = Class.forName("industries.angelic.behavioral.entity.Detail");
			awake = detail.getMethod("awake", Entity.class);
		} catch (ReflectiveOperationException e) {
			JASLog.log().warning("Behavioral has no Detail.awake. Counting every mob as awake.");
			return;
		}
		// The existing mob counter can still use awake() without the range fields.
		try {
			enabled = detail.getField("enabled");
			farRange = detail.getField("farRange");
		} catch (ReflectiveOperationException e) {
			JASLog.log().warning("Behavioral wake range unavailable. Leaving spawn locations unrestricted.");
		}
	}

	/** Maximum distance in blocks for a new spawn, or -1 when Behavioral imposes no limit. */
	public static int awakeRange() {
		resolve();
		try {
			if (enabled != null && farRange != null && enabled.getBoolean(null)) {
				return farRange.getInt(null);
			}
		} catch (IllegalAccessException | IllegalArgumentException e) {
			enabled = farRange = null;
			JASLog.log().warning("Cannot read Behavioral wake range. Leaving spawn locations unrestricted.");
		}
		return -1;
	}

	public static boolean isAwake(Entity entity) {
		resolve();
		if (awake == null) {
			return true;
		}
		try {
			return (Boolean) awake.invoke(null, entity);
		} catch (ReflectiveOperationException e) {
			return true;
		}
	}
}
