package com.ookasamoti.iroha.platform;

import com.ookasamoti.iroha.Iroha;
import java.util.ServiceLoader;

/**
 * Looks up the loader specific implementations of the platform services, declared in each loader's
 * META-INF/services.
 */
public final class Services {
	public static final IPlatformHelper PLATFORM = load(IPlatformHelper.class);

	private Services() {
	}

	public static <T> T load(final Class<T> clazz) {
		T service = ServiceLoader.load(clazz, Services.class.getClassLoader())
			.findFirst()
			.orElseThrow(() -> new NullPointerException("Failed to load service for " + clazz.getName()));
		Iroha.LOGGER.debug("Loaded {} for service {}", service, clazz);
		return service;
	}
}
