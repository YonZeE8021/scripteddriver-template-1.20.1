package com.dahuzhou.scripteddriver.mixin;

import com.dahuzhou.scripteddriver.client.ClientBoatScriptedTracker;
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
	 * Vanilla skips {@link net.minecraft.entity.vehicle.BoatEntity} movement on the server when the controlling
	 * passenger is a player ({@link Entity#isLogicalSideForUpdatingMovement} delegates to {@code isMainPlayer},
	 * which is false for {@link net.minecraft.server.network.ServerPlayerEntity}), so the client simulates the boat.
	 * Scripted boats must run movement on the server; clients that track the boat must not run local boat physics.
	 */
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
