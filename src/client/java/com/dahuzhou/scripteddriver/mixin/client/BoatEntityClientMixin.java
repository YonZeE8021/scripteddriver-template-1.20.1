package com.dahuzhou.scripteddriver.mixin.client;

import com.dahuzhou.scripteddriver.client.ClientBoatScriptedTracker;
import net.minecraft.entity.vehicle.BoatEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(BoatEntity.class)
public abstract class BoatEntityClientMixin {
	@Shadow
	private float yawVelocity;

	@Inject(method = "tick", at = @At("HEAD"))
	private void scriptedDriverClient$tickHead(CallbackInfo ci) {
		BoatEntity self = (BoatEntity) (Object) this;
		if (self.getWorld().isClient() && ClientBoatScriptedTracker.isScriptedBoat(self.getUuid())) {
			this.yawVelocity = 0.0f;
		}
	}

	@ModifyVariable(method = "setInputs", at = @At("HEAD"), ordinal = 0, argsOnly = true)
	private boolean scriptedDriverClient$neutralLeft(boolean pressingLeft) {
		BoatEntity self = (BoatEntity) (Object) this;
		return scriptedDriverClient$scriptedInputsNeutral(self) ? false : pressingLeft;
	}

	@ModifyVariable(method = "setInputs", at = @At("HEAD"), ordinal = 1, argsOnly = true)
	private boolean scriptedDriverClient$neutralRight(boolean pressingRight) {
		BoatEntity self = (BoatEntity) (Object) this;
		return scriptedDriverClient$scriptedInputsNeutral(self) ? false : pressingRight;
	}

	@ModifyVariable(method = "setInputs", at = @At("HEAD"), ordinal = 2, argsOnly = true)
	private boolean scriptedDriverClient$neutralForward(boolean pressingForward) {
		BoatEntity self = (BoatEntity) (Object) this;
		return scriptedDriverClient$scriptedInputsNeutral(self) ? false : pressingForward;
	}

	@ModifyVariable(method = "setInputs", at = @At("HEAD"), ordinal = 3, argsOnly = true)
	private boolean scriptedDriverClient$neutralBack(boolean pressingBack) {
		BoatEntity self = (BoatEntity) (Object) this;
		return scriptedDriverClient$scriptedInputsNeutral(self) ? false : pressingBack;
	}

	private static boolean scriptedDriverClient$scriptedInputsNeutral(BoatEntity self) {
		return self.getWorld().isClient() && ClientBoatScriptedTracker.isScriptedBoat(self.getUuid());
	}

	@Inject(method = "tick", at = @At("TAIL"))
	private void scriptedDriverClient$afterBoatTick(CallbackInfo ci) {
		BoatEntity self = (BoatEntity) (Object) this;
		if (scriptedDriverClient$scriptedInputsNeutral(self)) {
			this.yawVelocity = 0.0f;
			self.setInputs(false, false, false, false);
		}
	}
}
