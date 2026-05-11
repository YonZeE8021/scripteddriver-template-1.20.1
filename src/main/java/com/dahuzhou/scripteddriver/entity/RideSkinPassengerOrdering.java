package com.dahuzhou.scripteddriver.entity;

import com.dahuzhou.scripteddriver.ScriptedDriver;
import com.dahuzhou.scripteddriver.driver.DriverManager;
import com.dahuzhou.scripteddriver.fakeplayer.ScriptedDriverFakePlayer;
import com.dahuzhou.scripteddriver.mixin.EntityPassengersAccessor;
import com.google.common.collect.ImmutableList;
import net.minecraft.entity.Entity;
import net.minecraft.entity.vehicle.AbstractMinecartEntity;
import net.minecraft.entity.vehicle.BoatEntity;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.world.World;

import java.util.ArrayList;
import java.util.List;

/**
 * Keeps {@link ScriptedDriverFakePlayer} first in the passenger list and real players after, so driver seat order stays correct.
 */
public final class RideSkinPassengerOrdering {
	private RideSkinPassengerOrdering() {
	}

	public static void tickVehicleIfNeeded(Entity vehicle) {
		World world = vehicle.getWorld();
		if (world.isClient || !DriverManager.get().isDriven(vehicle)) {
			return;
		}
		if (!(vehicle instanceof BoatEntity) && !(vehicle instanceof AbstractMinecartEntity)) {
			return;
		}
		List<Entity> passengers = new ArrayList<>(vehicle.getPassengerList());
		ScriptedDriverFakePlayer dummy = null;
		List<ServerPlayerEntity> players = new ArrayList<>();
		for (Entity p : passengers) {
			if (p instanceof ScriptedDriverFakePlayer r) {
				dummy = r;
			} else if (p instanceof ServerPlayerEntity sp) {
				players.add(sp);
			}
		}
		if (dummy == null || players.isEmpty()) {
			return;
		}
		if (passengers.indexOf(dummy) == 0) {
			return;
		}
		try {
			EntityPassengersAccessor acc = (EntityPassengersAccessor) vehicle;
			ImmutableList<Entity> cur = acc.scripteddriver$getPassengerList();
			ArrayList<Entity> mutable = new ArrayList<>(cur);
			if (!mutable.remove(dummy)) {
				remountByStopRiding(vehicle, passengers, dummy, players);
				return;
			}
			mutable.add(0, dummy);
			acc.scripteddriver$setPassengerList(ImmutableList.copyOf(mutable));
		} catch (RuntimeException e) {
			ScriptedDriver.LOGGER.warn("原位调整乘客顺序失败，回退为重挂: {}", e.toString());
			remountByStopRiding(vehicle, passengers, dummy, players);
		}
	}

	private static void remountByStopRiding(Entity vehicle, List<Entity> passengers,
			ScriptedDriverFakePlayer dummy, List<ServerPlayerEntity> players) {
		List<Entity> others = new ArrayList<>();
		for (Entity p : passengers) {
			if (p != dummy && !players.contains(p)) {
				others.add(p);
			}
		}
		for (Entity p : passengers) {
			p.stopRiding();
		}
		dummy.startRiding(vehicle, true);
		for (ServerPlayerEntity sp : players) {
			sp.startRiding(vehicle, true);
		}
		for (Entity o : others) {
			o.startRiding(vehicle, true);
		}
	}
}
