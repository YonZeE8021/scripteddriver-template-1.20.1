package com.dahuzhou.scripteddriver.mixin;

import com.dahuzhou.scripteddriver.driver.DriverManager;
import net.minecraft.entity.vehicle.BoatEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(BoatEntity.class)
public abstract class BoatEntityMixin {
	@Shadow
	private float yawVelocity;

	@Inject(method = "tick", at = @At("HEAD"))
	private void scriptedDriver$tickHead(CallbackInfo ci) {
		BoatEntity self = (BoatEntity) (Object) this;
		if (DriverManager.get().isDriven(self)) {
			this.yawVelocity = 0.0f;
		}
	}

	@ModifyVariable(method = "setInputs", at = @At("HEAD"), ordinal = 0, argsOnly = true)
	private boolean scriptedDriver$neutralLeft(boolean pressingLeft) {
		BoatEntity self = (BoatEntity) (Object) this;
		return DriverManager.get().isDriven(self) ? false : pressingLeft;
	}

	@ModifyVariable(method = "setInputs", at = @At("HEAD"), ordinal = 1, argsOnly = true)
	private boolean scriptedDriver$neutralRight(boolean pressingRight) {
		BoatEntity self = (BoatEntity) (Object) this;
		return DriverManager.get().isDriven(self) ? false : pressingRight;
	}

	@ModifyVariable(method = "setInputs", at = @At("HEAD"), ordinal = 2, argsOnly = true)
	private boolean scriptedDriver$neutralForward(boolean pressingForward) {
		BoatEntity self = (BoatEntity) (Object) this;
		return DriverManager.get().isDriven(self) ? false : pressingForward;
	}

	@ModifyVariable(method = "setInputs", at = @At("HEAD"), ordinal = 3, argsOnly = true)
	private boolean scriptedDriver$neutralBack(boolean pressingBack) {
		BoatEntity self = (BoatEntity) (Object) this;
		return DriverManager.get().isDriven(self) ? false : pressingBack;
	}

	@Inject(method = "tick", at = @At("TAIL"))
	private void scriptedDriver$afterBoatTick(CallbackInfo ci) {
		BoatEntity self = (BoatEntity) (Object) this;
		if (DriverManager.get().isDriven(self)) {
			this.yawVelocity = 0.0f;
			self.setInputs(false, false, false, false);
			DriverManager.get().applySteering(self);
		}
	}
}
