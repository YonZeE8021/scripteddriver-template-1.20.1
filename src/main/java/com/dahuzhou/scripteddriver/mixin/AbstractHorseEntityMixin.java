package com.dahuzhou.scripteddriver.mixin;

import com.dahuzhou.scripteddriver.driver.DriverManager;
import net.minecraft.entity.passive.AbstractHorseEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 马类在 {@link AbstractHorseEntity#tick} 中于 {@link net.minecraft.entity.LivingEntity#tick} 之后还有收尾逻辑；
 * 假玩家骑乘时 {@link net.minecraft.entity.LivingEntity#travelControlled} 会先清零速度，须在整条 tick 链最后再写脚本速度。
 */
@Mixin(AbstractHorseEntity.class)
public class AbstractHorseEntityMixin {
	@Inject(method = "tick", at = @At("TAIL"))
	private void scriptedDriver$afterHorseTick(CallbackInfo ci) {
		AbstractHorseEntity self = (AbstractHorseEntity) (Object) this;
		if (!self.getWorld().isClient() && DriverManager.get().isDriven(self)) {
			DriverManager.get().applySteering(self);
		}
	}
}
