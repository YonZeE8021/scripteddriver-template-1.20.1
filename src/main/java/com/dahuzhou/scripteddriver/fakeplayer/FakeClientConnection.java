package com.dahuzhou.scripteddriver.fakeplayer;

import io.netty.channel.embedded.EmbeddedChannel;
import net.minecraft.network.ClientConnection;
import net.minecraft.network.NetworkSide;
import org.jetbrains.annotations.Nullable;

import java.lang.reflect.Field;

/**
 * Minimal in-memory connection so {@link net.minecraft.server.PlayerManager} can accept a fake {@link net.minecraft.server.network.ServerPlayerEntity}.
 */
public final class FakeClientConnection extends ClientConnection {
	public FakeClientConnection() {
		super(NetworkSide.SERVERBOUND);
		setEmbeddedChannel();
	}

	private void setEmbeddedChannel() {
		try {
			Field ch = ClientConnection.class.getDeclaredField("channel");
			ch.setAccessible(true);
			ch.set(this, new EmbeddedChannel());
		} catch (ReflectiveOperationException e) {
			throw new RuntimeException("ScriptedDriver: could not init fake connection channel", e);
		}
	}

	public void setReadOnly() {
	}

	@Override
	public void disconnect(net.minecraft.text.Text disconnectReason) {
	}

	@Override
	public void send(net.minecraft.network.packet.Packet<?> packet, @Nullable net.minecraft.network.PacketCallbacks callbacks) {
	}

	@Override
	public void tick() {
	}

	@Override
	public void handleDisconnection() {
	}
}
