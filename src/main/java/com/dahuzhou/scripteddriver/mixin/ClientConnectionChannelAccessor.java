package com.dahuzhou.scripteddriver.mixin;

import io.netty.channel.Channel;
import net.minecraft.network.ClientConnection;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/**
 * Injects accessors into {@link ClientConnection} so a fake connection can install an {@link io.netty.channel.embedded.EmbeddedChannel}.
 * <p>
 * Using {@code getDeclaredField("channel")} is unsafe: at runtime the JVM uses intermediary names, so the Yarn name
 * {@code channel} is not a literal field id. Mixin accessors are remapped by Loom like normal field references.
 */
@Mixin(ClientConnection.class)
public interface ClientConnectionChannelAccessor {
	@Accessor("channel")
	void scripteddriver$setChannel(Channel channel);
}
