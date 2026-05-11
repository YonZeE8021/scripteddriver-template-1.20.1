package com.dahuzhou.scripteddriver.driver;

import com.dahuzhou.scripteddriver.fakeplayer.ScriptedDriverFakePlayer;
import net.minecraft.entity.Entity;
import net.minecraft.registry.RegistryKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;
import org.jetbrains.annotations.Nullable;

import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ThreadLocalRandom;

/**
 * Maps four-digit driver IDs and puller UUIDs to {@link DriverSession}; discards entity groups on route end.
 */
public final class DriverSessionRegistry {
	private static final DriverSessionRegistry INSTANCE = new DriverSessionRegistry();
	private static final int DRIVER_ID_MIN = 1000;
	private static final int DRIVER_ID_MAX = 9999;

	private final ConcurrentHashMap<String, DriverSession> byId = new ConcurrentHashMap<>();
	private final ConcurrentHashMap<UUID, String> pullerToId = new ConcurrentHashMap<>();
	private final ConcurrentHashMap<UUID, String> fakePlayerToDriverId = new ConcurrentHashMap<>();

	private DriverSessionRegistry() {
	}

	public static DriverSessionRegistry get() {
		return INSTANCE;
	}

	private static String formatDriverId(int n) {
		return String.format("%04d", n);
	}

	/**
	 * Registers a new session; does not start driving.
	 */
	public DriverSession registerNewSession(ServerWorld world, UUID pullerUuid, @Nullable UUID cartUuid,
			@Nullable UUID fakePlayerUuid, String routeName, double speedBlocksPerSecond,
			float pullerStepHeightBeforeDrive) {
		for (int attempt = 0; attempt < 64; attempt++) {
			int n = ThreadLocalRandom.current().nextInt(DRIVER_ID_MIN, DRIVER_ID_MAX + 1);
			String id = formatDriverId(n);
			DriverSession session = new DriverSession(
					id,
					world.getRegistryKey(),
					pullerUuid,
					cartUuid,
					fakePlayerUuid,
					routeName,
					speedBlocksPerSecond,
					0.0,
					Float.NaN,
					pullerStepHeightBeforeDrive);
			if (byId.putIfAbsent(id, session) == null) {
				pullerToId.put(pullerUuid, id);
				if (fakePlayerUuid != null) {
					fakePlayerToDriverId.put(fakePlayerUuid, id);
				}
				return session;
			}
		}
		throw new IllegalStateException("scripteddriver: could not allocate driver id");
	}

	public @Nullable DriverSession getByDriverId(String id) {
		return byId.get(id);
	}

	public @Nullable DriverSession getByPullerUuid(UUID pullerUuid) {
		String id = pullerToId.get(pullerUuid);
		if (id == null) {
			return null;
		}
		return byId.get(id);
	}

	public @Nullable DriverSession getByFakePlayerUuid(UUID fakePlayerUuid) {
		String id = fakePlayerToDriverId.get(fakePlayerUuid);
		if (id == null) {
			return null;
		}
		return byId.get(id);
	}

	/**
	 * Nearest registered driver group in this dimension that has at least one loaded, alive member
	 * (puller, cart, or fake player in this world).
	 */
	public record NearestDriverLookup(DriverSession session, double distanceBlocks) {
	}

	/**
	 * @return null if no session in this dimension has any loaded group entity near the query.
	 */
	public @Nullable NearestDriverLookup findNearestLoadedGroup(ServerWorld world, Vec3d pos) {
		RegistryKey<World> key = world.getRegistryKey();
		DriverSession best = null;
		double bestSq = Double.POSITIVE_INFINITY;
		for (DriverSession session : byId.values()) {
			if (!session.worldKey().equals(key)) {
				continue;
			}
			double sq = minSquaredDistanceToLoadedGroup(world, session, pos);
			if (sq < bestSq) {
				bestSq = sq;
				best = session;
			}
		}
		if (best == null || bestSq == Double.POSITIVE_INFINITY) {
			return null;
		}
		return new NearestDriverLookup(best, Math.sqrt(bestSq));
	}

	public boolean hasAnySessionInWorld(RegistryKey<World> worldKey) {
		for (DriverSession session : byId.values()) {
			if (session.worldKey().equals(worldKey)) {
				return true;
			}
		}
		return false;
	}

	private static double minSquaredDistanceToLoadedGroup(ServerWorld world, DriverSession session, Vec3d pos) {
		double best = Double.POSITIVE_INFINITY;
		Entity puller = world.getEntity(session.pullerUuid());
		if (puller != null && puller.isAlive()) {
			best = Math.min(best, puller.squaredDistanceTo(pos));
		}
		if (session.cartUuid() != null) {
			Entity cart = world.getEntity(session.cartUuid());
			if (cart != null && cart.isAlive()) {
				best = Math.min(best, cart.squaredDistanceTo(pos));
			}
		}
		if (session.fakePlayerUuid() != null) {
			MinecraftServer server = world.getServer();
			if (server != null) {
				ServerPlayerEntity fake = server.getPlayerManager().getPlayer(session.fakePlayerUuid());
				if (fake != null
						&& fake.isAlive()
						&& fake.getWorld().getRegistryKey().equals(world.getRegistryKey())) {
					best = Math.min(best, fake.squaredDistanceTo(pos));
				}
			}
		}
		return best;
	}

	public void unregister(DriverSession session) {
		byId.remove(session.driverId());
		pullerToId.remove(session.pullerUuid());
		if (session.fakePlayerUuid() != null) {
			fakePlayerToDriverId.remove(session.fakePlayerUuid());
		}
	}

	/**
	 * Removes fake (if online), discards cart then puller, clears registry. Safe if session already unregistered.
	 */
	public void discardGroupEntities(ServerWorld world, DriverSession session) {
		DriverManager.get().remove(world, session.pullerUuid());
		MinecraftServer server = world.getServer();
		UUID fakeUuid = session.fakePlayerUuid();
		if (fakeUuid != null && server != null) {
			ServerPlayerEntity fake = server.getPlayerManager().getPlayer(fakeUuid);
			if (fake != null) {
				server.getPlayerManager().remove(fake);
			}
		}
		Entity cart = session.cartUuid() != null ? world.getEntity(session.cartUuid()) : null;
		if (cart != null && cart.isAlive()) {
			cart.discard();
		}
		Entity puller = world.getEntity(session.pullerUuid());
		if (puller != null && puller.isAlive()) {
			puller.discard();
		}
		unregister(session);
	}

	/**
	 * Discards by UUIDs after restart (no {@link DriverSession} in memory). Removes any online fake with that UUID.
	 */
	public static void discardGroupByUuids(ServerWorld world, UUID pullerUuid, @Nullable UUID cartUuid,
			@Nullable UUID fakeUuid) {
		DriverManager.get().remove(world, pullerUuid);
		MinecraftServer server = world.getServer();
		if (fakeUuid != null && server != null) {
			ServerPlayerEntity p = server.getPlayerManager().getPlayer(fakeUuid);
			if (p instanceof ScriptedDriverFakePlayer) {
				server.getPlayerManager().remove(p);
			}
		}
		if (cartUuid != null) {
			Entity cart = world.getEntity(cartUuid);
			if (cart != null && cart.isAlive()) {
				cart.discard();
			}
		}
		Entity puller = world.getEntity(pullerUuid);
		if (puller != null && puller.isAlive()) {
			puller.discard();
		}
	}
}
