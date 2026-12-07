package com.assetsadditions.core;

import java.lang.reflect.Method;

/** Whether an Iris shader pack is in use (no dependency on Iris: it is looked up by name) */
public final class IrisCompat {
	private static boolean looked;
	private static Object api;
	private static Method inUse;

	private IrisCompat() {}

	public static boolean shadersOn() {
		if (!looked) {
			looked = true;

			// Iris (new package), then Oculus / older Iris (the package they kept)
			for (String name : new String[] {"net.irisshaders.iris.api.v0.IrisApi", "net.coderbot.iris.api.v0.IrisApi"}) {
				try {
					final Class<?> type = Class.forName(name);

					api = type.getMethod("getInstance").invoke(null);
					inUse = type.getMethod("isShaderPackInUse");

					break;
				}
				catch (ReflectiveOperationException | LinkageError ex) {
					api = null;
				}
			}
		}

		try {
			return api != null && (Boolean)inUse.invoke(api);
		}
		catch (ReflectiveOperationException | RuntimeException ex) {
			return false;
		}
	}
}
