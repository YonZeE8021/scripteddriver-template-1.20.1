package com.dahuzhou.scripteddriver.client;

import com.dahuzhou.scripteddriver.network.RoutePreviewPackets;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.util.math.Vec3d;

import java.util.ArrayList;
import java.util.List;

public class ScriptedDriverClient implements ClientModInitializer {
	@Override
	public void onInitializeClient() {
		ClientPlayNetworking.registerGlobalReceiver(RoutePreviewPackets.ROUTE_PREVIEW_S2C, (client, handler, buf, responseSender) -> {
			int n = buf.readVarInt();
			List<Vec3d> list = new ArrayList<>(n);
			for (int i = 0; i < n; i++) {
				list.add(new Vec3d(buf.readDouble(), buf.readDouble(), buf.readDouble()));
			}
			client.execute(() -> RoutePreviewState.setRoute(list));
		});
		RoutePreviewRenderer.register();
	}
}
