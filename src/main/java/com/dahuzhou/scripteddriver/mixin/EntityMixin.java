package com.dahuzhou.scripteddriver.mixin;

import com.dahuzhou.scripteddriver.client.ClientBoatScriptedTracker;
import com.dahuzhou.scripteddriver.driver.DriverManager;
import com.dahuzhou.scripteddriver.entity.RideSkinPassengerOrdering;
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
			RideSkinPassengerOrdering.tickVehicleIfNeeded(self);
			return;
		}
		DriverManager.get().applySteering(self);
	}
}
