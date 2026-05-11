package com.dahuzhou.scripteddriver.client;

import net.minecraft.util.Identifier;

/**
 * Channel IDs must match the server mod {@code scripteddriver} (namespace + paths).
 */
public final class ClientNetworkingIds {
	public static final String NAMESPACE = "scripteddriver";
	public static final Identifier BOAT_SCRIPTED_S2C = new Identifier(NAMESPACE, "boat_scripted");
	public static final Identifier ROUTE_PREVIEW_S2C = new Identifier(NAMESPACE, "route_preview");

	private ClientNetworkingIds() {
	}
}
