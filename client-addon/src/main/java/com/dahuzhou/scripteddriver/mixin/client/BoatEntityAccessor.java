package com.dahuzhou.scripteddriver.mixin.client;

import net.minecraft.entity.vehicle.BoatEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(BoatEntity.class)
public interface BoatEntityAccessor {
	@Accessor("boatYaw")
	double scripteddriver_getBoatYaw();

	@Accessor("boatPitch")
	double scripteddriver_getBoatPitch();

	@Accessor("boatYaw")
	void scripteddriver_setBoatYaw(double yawDegrees);

	@Accessor("boatPitch")
	void scripteddriver_setBoatPitch(double pitchDegrees);
}
