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
	private static final double SCRIPTED_PADDLE_MIN_VEL_SQ = 1.0e-8;

	@Shadow
	private float yawVelocity;

	@Inject(method = "tick", at = @At(value = "INVOKE", target = "Lnet/minecraft/entity/vehicle/BoatEntity;updateVelocity()V", shift = At.Shift.BEFORE))
	private void scriptedDriver$paddleAnimationWhileMoving(CallbackInfo ci) {
		BoatEntity self = (BoatEntity) (Object) this;
		if (self.getWorld().isClient() || !DriverManager.get().isDriven(self)) {
			return;
		}
		if (self.getVelocity().lengthSquared() > SCRIPTED_PADDLE_MIN_VEL_SQ) {
			self.setPaddleMovings(true, true);
		}
	}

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

	/**
	 * Skip vanilla {@code updateVelocity} for scripted boats. With a {@link net.minecraft.server.network.ServerPlayerEntity}
	 * as controlling passenger, vanilla passenger branches can zero horizontal motion; TAIL-only steering can still leave the boat
	 * frozen. Cancelling the whole method matches the empty-boat path while {@link DriverManager#applySteering} supplies motion.
	 */
	@Inject(method = "updateVelocity", at = @At("HEAD"), cancellable = true)
	private void scriptedDriver$replaceUpdateVelocityForScriptedBoat(CallbackInfo ci) {
		BoatEntity self = (BoatEntity) (Object) this;
		if (self.getWorld().isClient() || !DriverManager.get().isDriven(self)) {
			return;
		}
		ci.cancel();
		DriverManager.get().applySteering(self);
	}

	@Inject(method = "tick", at = @At("TAIL"))
	private void scriptedDriver$afterBoatTick(CallbackInfo ci) {
		BoatEntity self = (BoatEntity) (Object) this;
		if (!self.getWorld().isClient() && DriverManager.get().isDriven(self)) {
			this.yawVelocity = 0.0f;
			self.setInputs(false, false, false, false);
		}
	}
}
