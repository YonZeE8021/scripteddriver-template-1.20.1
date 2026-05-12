package com.dahuzhou.scripteddriver.fakeplayer;

import com.dahuzhou.scripteddriver.mixin.ClientConnectionChannelAccessor;
import io.netty.channel.embedded.EmbeddedChannel;
import net.minecraft.network.ClientConnection;
import net.minecraft.network.NetworkSide;
import org.jetbrains.annotations.Nullable;

/**
 * Minimal in-memory connection so {@link net.minecraft.server.PlayerManager} can accept a fake {@link net.minecraft.server.network.ServerPlayerEntity}.
 * <p>
 * The Netty channel is assigned via {@link ClientConnectionChannelAccessor} so field names match the active mappings (development Yarn vs. production intermediary).
 */
public final class FakeClientConnection extends ClientConnection {
	public FakeClientConnection() {
		super(NetworkSide.SERVERBOUND);
		((ClientConnectionChannelAccessor) (Object) this).scripteddriver$setChannel(new EmbeddedChannel());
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
