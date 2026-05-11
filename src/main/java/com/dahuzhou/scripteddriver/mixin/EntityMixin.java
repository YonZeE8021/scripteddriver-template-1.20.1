package com.dahuzhou.scripteddriver.mixin;

import com.dahuzhou.scripteddriver.client.ClientBoatScriptedTracker;
import com.dahuzhou.scripteddriver.client.ClientBoatYawSmoother;
import com.dahuzhou.scripteddriver.driver.DriverManager;
import net.minecraft.entity.Entity;
import net.minecraft.entity.vehicle.AbstractMinecartEntity;
import net.minecraft.entity.vehicle.BoatEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(Entity.class)
public class EntityMixin {
	/**
	 * 记录客户端从原版同步得到的船 yaw（专用包 {@link com.dahuzhou.scripteddriver.network.BoatDriverPackets#BOAT_YAW_S2C}
	 * 仍为主路径）。整合单机下实体未必走 {@link Entity#updateTrackedPositionAndAngles}。
	 */
	@Inject(method = "updatePositionAndAngles", at = @At("RETURN"))
	private void scriptedDriver$recordBoatYawAfterUpdatePositionAndAngles(double x, double y, double z, float yaw,
			float pitch, CallbackInfo ci) {
		scriptedDriver$recordScriptedBoatNetworkYawIfNeeded(yaw);
	}

	@Inject(method = "updateTrackedPositionAndAngles", at = @At("RETURN"))
	private void scriptedDriver$recordBoatYawAfterTrackedSync(double x, double y, double z, float yaw, float pitch,
			int interpolationSteps, boolean interpolate, CallbackInfo ci) {
		scriptedDriver$recordScriptedBoatNetworkYawIfNeeded(yaw);
	}

	private void scriptedDriver$recordScriptedBoatNetworkYawIfNeeded(float yawDegrees) {
		Entity self = (Entity) (Object) this;
		if (!self.getWorld().isClient()) {
			return;
		}
		if (!(self instanceof BoatEntity)) {
			return;
		}
		if (!ClientBoatScriptedTracker.isScriptedBoat(self.getUuid())) {
			return;
		}
		ClientBoatYawSmoother.onNetworkBoatYaw(self.getUuid(), yawDegrees);
	}

	@Inject(method = "isLogicalSideForUpdatingMovement", at = @At("HEAD"), cancellable = true)
	private void scriptedDriver$scriptedBoatMovementSide(CallbackInfoReturnable<Boolean> cir) {
		Entity self = (Entity) (Object) this;
		if (!(self instanceof BoatEntity)) {
			return;
		}
		if (self.getWorld().isClient) {
			if (ClientBoatScriptedTracker.isScriptedBoat(self.getUuid())) {
				cir.setReturnValue(false);
			}
		} else if (DriverManager.get().isDriven(self)) {
			cir.setReturnValue(true);
		}
	}

	@Inject(method = "tick", at = @At("TAIL"))
	private void scriptedDriver$afterEntityTick(CallbackInfo ci) {
		Entity self = (Entity) (Object) this;
		if (!DriverManager.get().isDriven(self)) {
			return;
		}
		if (self instanceof BoatEntity || self instanceof AbstractMinecartEntity) {
			return;
		}
		DriverManager.get().applySteering(self);
	}
}
