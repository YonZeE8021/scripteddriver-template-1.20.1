package com.dahuzhou.scripteddriver.mixin;

import com.dahuzhou.scripteddriver.client.ClientBoatScriptedTracker;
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
	private static final double SCRIPTED_PADDLE_MIN_VEL_SQ = 1.0e-8;

	@Shadow
	private float yawVelocity;

	@Inject(method = "tick", at = @At(value = "INVOKE", target = "Lnet/minecraft/entity/vehicle/BoatEntity;updateVelocity()V", shift = At.Shift.BEFORE))
	private void scriptedDriver$paddleAnimationWhileMoving(CallbackInfo ci) {
		BoatEntity self = (BoatEntity) (Object) this;
		if (self.getWorld().isClient() || !DriverManager.get().isDriven(self)) {
			return;
		}
		// 紧随原版「非玩家首位乘客则关桨」之后：脚本船按速度重新打开双桨，供本 tick 内桨相位推进与同步客户端
		if (self.getVelocity().lengthSquared() > SCRIPTED_PADDLE_MIN_VEL_SQ) {
			self.setPaddleMovings(true, true);
		}
	}

	@Inject(method = "tick", at = @At("HEAD"))
	private void scriptedDriver$tickHead(CallbackInfo ci) {
		BoatEntity self = (BoatEntity) (Object) this;
		boolean scriptedClient = self.getWorld().isClient() && ClientBoatScriptedTracker.isScriptedBoat(self.getUuid());
		if (DriverManager.get().isDriven(self) || scriptedClient) {
			this.yawVelocity = 0.0f;
		}
	}

	@ModifyVariable(method = "setInputs", at = @At("HEAD"), ordinal = 0, argsOnly = true)
	private boolean scriptedDriver$neutralLeft(boolean pressingLeft) {
		BoatEntity self = (BoatEntity) (Object) this;
		return scriptedDriver$scriptedInputsNeutral(self) ? false : pressingLeft;
	}

	@ModifyVariable(method = "setInputs", at = @At("HEAD"), ordinal = 1, argsOnly = true)
	private boolean scriptedDriver$neutralRight(boolean pressingRight) {
		BoatEntity self = (BoatEntity) (Object) this;
		return scriptedDriver$scriptedInputsNeutral(self) ? false : pressingRight;
	}

	@ModifyVariable(method = "setInputs", at = @At("HEAD"), ordinal = 2, argsOnly = true)
	private boolean scriptedDriver$neutralForward(boolean pressingForward) {
		BoatEntity self = (BoatEntity) (Object) this;
		return scriptedDriver$scriptedInputsNeutral(self) ? false : pressingForward;
	}

	@ModifyVariable(method = "setInputs", at = @At("HEAD"), ordinal = 3, argsOnly = true)
	private boolean scriptedDriver$neutralBack(boolean pressingBack) {
		BoatEntity self = (BoatEntity) (Object) this;
		return scriptedDriver$scriptedInputsNeutral(self) ? false : pressingBack;
	}

	private static boolean scriptedDriver$scriptedInputsNeutral(BoatEntity self) {
		return DriverManager.get().isDriven(self)
				|| self.getWorld().isClient() && ClientBoatScriptedTracker.isScriptedBoat(self.getUuid());
	}

	@Inject(method = "tick", at = @At("TAIL"))
	private void scriptedDriver$afterBoatTick(CallbackInfo ci) {
		BoatEntity self = (BoatEntity) (Object) this;
		if (scriptedDriver$scriptedInputsNeutral(self)) {
			this.yawVelocity = 0.0f;
			self.setInputs(false, false, false, false);
		}
	}
}
