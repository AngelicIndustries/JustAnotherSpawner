package jas.common;

import java.lang.reflect.Method;

import net.minecraft.entity.Entity;
import cpw.mods.fml.common.Loader;

/**
 * Whether Behavioral counts a mob as awake, near enough to players to act, or asleep farther off. Reached by
 * reflection, so Just Another Spawner runs without Behavioral; without it every mob counts as awake.
 */
public final class BehavioralAwake {

	private static Method awake;
	private static boolean resolved;

	private BehavioralAwake() {
	}

	public static boolean isAwake(Entity entity) {
		if (!resolved) {
			resolved = true;
			if (Loader.isModLoaded("behavioral")) {
				try {
					awake = Class.forName("industries.angelic.behavioral.entity.Detail").getMethod("awake", Entity.class);
				} catch (ReflectiveOperationException e) {
					JASLog.log().warning("Behavioral has no Detail.awake; counting every mob as awake");
				}
			}
		}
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
