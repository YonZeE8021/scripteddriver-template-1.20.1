package com.dahuzhou.scripteddriver;

import java.util.concurrent.ThreadLocalRandom;

/**
 * Per JVM server run token: written on spawned scripted-driver entities so chunk reload keeps them,
 * while a full server restart gets a new token and {@link com.dahuzhou.scripteddriver.mixin.ScriptedDriverEntityGroupMixin}
 * can discard stale groups.
 */
public final class ScriptedDriverRuntime {
	private static volatile long sessionToken = ThreadLocalRandom.current().nextLong();

	private ScriptedDriverRuntime() {
	}

	public static long getSessionToken() {
		return sessionToken;
	}

	public static void refreshSessionToken() {
		sessionToken = ThreadLocalRandom.current().nextLong();
	}
}
