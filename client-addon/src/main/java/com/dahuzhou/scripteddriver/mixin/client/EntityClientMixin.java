package com.dahuzhou.scripteddriver.mixin.client;

import com.dahuzhou.scripteddriver.client.ClientBoatScriptedTracker;
import net.minecraft.entity.Entity;
import net.minecraft.entity.vehicle.BoatEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(Entity.class)
public class EntityClientMixin {
	@Inject(method = "isLogicalSideForUpdatingMovement", at = @At("HEAD"), cancellable = true)
	private void scriptedDriverClient$scriptedBoatMovementSide(CallbackInfoReturnable<Boolean> cir) {
		Entity self = (Entity) (Object) this;
		if (!(self instanceof BoatEntity)) {
			return;
		}
		if (self.getWorld().isClient() && ClientBoatScriptedTracker.isScriptedBoat(self.getUuid())) {
			cir.setReturnValue(false);
		}
	}
}
