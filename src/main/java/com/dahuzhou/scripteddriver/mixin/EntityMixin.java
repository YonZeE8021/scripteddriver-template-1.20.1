package com.dahuzhou.scripteddriver.mixin;

import com.dahuzhou.scripteddriver.driver.DriverManager;
import net.minecraft.entity.Entity;
import net.minecraft.entity.vehicle.AbstractMinecartEntity;
import net.minecraft.entity.vehicle.BoatEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Entity.class)
public class EntityMixin {
	@Inject(method = "updatePassengerPosition", at = @At("TAIL"))
	private void scriptedDriver$afterPassengerPosition(net.minecraft.entity.Entity passenger, CallbackInfo ci) {
		Entity self = (Entity) (Object) this;
		if (self instanceof BoatEntity boat && DriverManager.get().isDriven(boat)) {
			DriverManager.get().applySteering(boat);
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
