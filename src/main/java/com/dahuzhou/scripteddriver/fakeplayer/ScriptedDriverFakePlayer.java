package com.dahuzhou.scripteddriver.fakeplayer;

import com.dahuzhou.scripteddriver.ScriptedDriver;
import com.dahuzhou.scripteddriver.driver.DriverManager;
import com.mojang.authlib.GameProfile;
import net.minecraft.entity.Entity;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.math.MathHelper;
import net.minecraft.world.GameMode;
import org.jetbrains.annotations.Nullable;

/**
 * Server-side fake player used as a mount passenger with a real {@link GameProfile} (skin syncs to vanilla clients).
 * Uses {@link GameMode#CREATIVE} (not spectator): as first boat passenger, spectator breaks vanilla boat velocity logic
 * and can cancel scripted motion from {@link com.dahuzhou.scripteddriver.driver.DriverManager}.
 * <p>
 * {@link #allowsServerListing()} is false so the vanilla player list packet marks this player as not listed, which
 * hides in-game TAB entries and the usual join/leave overlay for other clients (same idea as Carpet fake players).
 */
public final class ScriptedDriverFakePlayer extends ServerPlayerEntity {
	public ScriptedDriverFakePlayer(MinecraftServer server, ServerWorld world, GameProfile profile) {
		super(server, world, profile);
	}

	@Override
	public boolean allowsServerListing() {
		return false;
	}

	@Override
	public void tick() {
		super.tick();
		Entity vehicle = getVehicle();
		if (vehicle != null && vehicle.isAlive() && !getWorld().isClient()
				&& DriverManager.get().isDriven(vehicle)) {
			float y = MathHelper.wrapDegrees(vehicle.getYaw());
			setYaw(y);
			setBodyYaw(y);
			setHeadYaw(y);
			prevYaw = y;
			prevBodyYaw = y;
			prevHeadYaw = y;
			float p = vehicle.getPitch();
			setPitch(p);
			prevPitch = p;
		}
	}

	public static ScriptedDriverFakePlayer create(MinecraftServer server, ServerWorld world, GameProfile profile) {
		return new ScriptedDriverFakePlayer(server, world, profile);
	}

	/**
	 * Joins the world as a connected player, mounts {@code vehicle} as passenger (creative, not flying, invulnerable).
	 *
	 * @return the fake player on success, or {@code null} if mount failed (caller should discard
	 *         {@code vehicle} if appropriate)
	 */
	@Nullable
	public static ScriptedDriverFakePlayer joinWorldAndMount(ServerWorld world, Entity vehicle, GameProfile profile) {
		MinecraftServer server = world.getServer();
		ScriptedDriverFakePlayer player = create(server, world, profile);
		FakeClientConnection connection = new FakeClientConnection();
		try {
			server.getPlayerManager().onPlayerConnect(connection, player);
			player.teleport(world, vehicle.getX(), vehicle.getY(), vehicle.getZ(), vehicle.getYaw(), vehicle.getPitch());
			player.changeGameMode(GameMode.CREATIVE);
			player.getAbilities().flying = false;
			player.sendAbilitiesUpdate();
			player.setInvulnerable(true);
			player.setSilent(true);
			player.setCustomNameVisible(false);
			if (!player.startRiding(vehicle, true)) {
				ScriptedDriver.LOGGER.warn("Fake player failed to mount vehicle {}", vehicle.getUuid());
				server.getPlayerManager().remove(player);
				return null;
			}
			return player;
		} catch (Throwable t) {
			try {
				server.getPlayerManager().remove(player);
			} catch (Throwable removeErr) {
				t.addSuppressed(removeErr);
			}
			throw t;
		}
	}
}
