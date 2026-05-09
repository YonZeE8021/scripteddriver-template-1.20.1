package com.dahuzhou.scripteddriver.mixin;

import com.dahuzhou.scripteddriver.driver.DriverManager;
import net.minecraft.entity.vehicle.AbstractMinecartEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(AbstractMinecartEntity.class)
public class AbstractMinecartEntityMixin {
	@Inject(method = "tick", at = @At("TAIL"))
	private void scriptedDriver$afterMinecartTick(CallbackInfo ci) {
		AbstractMinecartEntity self = (AbstractMinecartEntity) (Object) this;
		if (DriverManager.get().isDriven(self)) {
			DriverManager.get().applySteering(self);
		}
	}
}
