package com.dahuzhou.scripteddriver.mixin;

import com.dahuzhou.scripteddriver.driver.DriverManager;
import com.dahuzhou.scripteddriver.entity.RideSkinPassengerOrdering;
import net.minecraft.entity.Entity;
import net.minecraft.entity.LivingEntity;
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
	 * 车厢参与实体碰撞外形时会挡住马的台阶抬升；{@link DriverManager#shouldSuppressMutualPushWithAttachedNiftyCart}
	 * 与牵引绑定一致。
	 */
	@Inject(method = "collidesWith", at = @At("HEAD"), cancellable = true)
	private void scriptedDriver$ignoreCollisionWithAttachedNiftyCart(Entity other, CallbackInfoReturnable<Boolean> cir) {
		Entity self = (Entity) (Object) this;
		if (self.getWorld().isClient()) {
			return;
		}
		if (DriverManager.get().shouldSuppressMutualPushWithAttachedNiftyCart(self, other)) {
			cir.setReturnValue(false);
		}
	}

	@Inject(method = "pushAwayFrom", at = @At("HEAD"), cancellable = true)
	private void scriptedDriver$cancelPushVsAttachedNiftyCart(Entity entity, CallbackInfo ci) {
		Entity self = (Entity) (Object) this;
		if (self.getWorld().isClient()) {
			return;
		}
		if (DriverManager.get().shouldSuppressMutualPushWithAttachedNiftyCart(self, entity)) {
			ci.cancel();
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
		if (self instanceof LivingEntity) {
			return;
		}
		DriverManager.get().applySteering(self);
	}
}
