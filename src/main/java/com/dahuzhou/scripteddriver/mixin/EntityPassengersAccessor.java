package com.dahuzhou.scripteddriver.mixin;

import com.google.common.collect.ImmutableList;
import net.minecraft.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/**
 * 访问 {@link Entity} 内部 {@code passengerList}（Yarn 名，类型为 ImmutableList），用于脚本载具上原位重排乘客顺序。
 */
@Mixin(Entity.class)
public interface EntityPassengersAccessor {
	@Accessor("passengerList")
	ImmutableList<Entity> scripteddriver$getPassengerList();

	@Accessor("passengerList")
	void scripteddriver$setPassengerList(ImmutableList<Entity> value);
}
