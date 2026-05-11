package com.dahuzhou.scripteddriver.mixin;

import com.dahuzhou.scripteddriver.driver.DriverManager;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.passive.AbstractHorseEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.util.math.Vec3d;
import org.objectweb.asm.Opcodes;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * {@link LivingEntity#tick} 在 {@code super.tick()} 之后仍会执行 {@code tickMovement()}；
 * 骑乘实体（如马上的假玩家）会在其中按骑手输入覆盖速度，因此脚本转向须在整段 tick 末尾执行。
 */
@Mixin(LivingEntity.class)
public class LivingEntityMixin {
	/**
	 * 假玩家骑乘时 {@link LivingEntity#travelControlled} 会 {@code setVelocity(ZERO)}。不在私有方法内对
	 * {@code setVelocity} 做 Redirect（易与字节码/映射失配）；在 {@link LivingEntity#tickMovement} 对
	 * {@code travelControlled} 调用前后缓存/恢复 {@code vy}。
	 */
	@Unique
	private boolean scripteddriver$vyCacheActive;
	@Unique
	private double scripteddriver$cachedVyForTravelControlled;

	@Inject(
			method = "tickMovement",
			at = @At(
					value = "INVOKE",
					opcode = Opcodes.INVOKESPECIAL,
					target = "Lnet/minecraft/entity/LivingEntity;travelControlled(Lnet/minecraft/entity/player/PlayerEntity;Lnet/minecraft/util/math/Vec3d;)V",
					shift = At.Shift.BEFORE))
	private void scriptedDriver$beforeTravelControlledCacheVy(CallbackInfo ci) {
		LivingEntity self = (LivingEntity) (Object) this;
		if (!self.getWorld().isClient()
				&& DriverManager.get().isDriven(self)
				&& !self.isLogicalSideForUpdatingMovement()) {
			scripteddriver$cachedVyForTravelControlled = self.getVelocity().y;
			scripteddriver$vyCacheActive = true;
		} else {
			scripteddriver$vyCacheActive = false;
		}
	}

	@Inject(
			method = "tickMovement",
			at = @At(
					value = "INVOKE",
					opcode = Opcodes.INVOKESPECIAL,
					target = "Lnet/minecraft/entity/LivingEntity;travelControlled(Lnet/minecraft/entity/player/PlayerEntity;Lnet/minecraft/util/math/Vec3d;)V",
					shift = At.Shift.AFTER))
	private void scriptedDriver$afterTravelControlledRestoreVy(CallbackInfo ci) {
		LivingEntity self = (LivingEntity) (Object) this;
		if (!scripteddriver$vyCacheActive) {
			return;
		}
		scripteddriver$vyCacheActive = false;
		if (!self.getWorld().isClient()
				&& DriverManager.get().isDriven(self)
				&& !self.isLogicalSideForUpdatingMovement()
				&& self.getControllingPassenger() instanceof PlayerEntity) {
			Vec3d v = self.getVelocity();
			self.setVelocity(v.x, scripteddriver$cachedVyForTravelControlled, v.z);
		}
	}

	@Inject(method = "tick", at = @At("TAIL"))
	private void scriptedDriver$afterLivingTick(CallbackInfo ci) {
		LivingEntity self = (LivingEntity) (Object) this;
		if (self instanceof AbstractHorseEntity) {
			return;
		}
		if (!self.getWorld().isClient() && DriverManager.get().isDriven(self)) {
			DriverManager.get().applySteering(self);
		}
	}
}
