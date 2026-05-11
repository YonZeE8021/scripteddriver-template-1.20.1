package com.dahuzhou.scripteddriver.mixin;

import com.dahuzhou.scripteddriver.driver.DriverManager;
import net.minecraft.entity.Entity;
import net.minecraft.util.math.Box;
import net.minecraft.world.EntityView;
import org.jetbrains.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

import java.util.List;
import java.util.function.Predicate;

/**
 * {@link EntityView#getEntityCollisions} builds shapes from {@code getOtherEntities}; wrapping the predicate
 * ensures the bound Nifty cart never enters the collision list even if {@link Entity#collidesWith} edge cases
 * would otherwise include it (e.g. step-up resolution).
 */
@Mixin(EntityView.class)
public interface EntityViewMixin {
	@Redirect(
			method = "getEntityCollisions",
			at = @At(
					value = "INVOKE",
					target = "Lnet/minecraft/world/EntityView;getOtherEntities(Lnet/minecraft/entity/Entity;Lnet/minecraft/util/math/Box;Ljava/util/function/Predicate;)Ljava/util/List;"))
	private static List<Entity> scriptedDriver$excludeAttachedCartFromEntityCollisions(
			EntityView world,
			@Nullable Entity entity,
			Box box,
			Predicate<Entity> predicate) {
		if (entity == null || entity.getWorld().isClient()) {
			return world.getOtherEntities(entity, box, predicate);
		}
		Predicate<Entity> wrapped = other -> {
			if (DriverManager.get().shouldSuppressMutualPushWithAttachedNiftyCart(entity, other)) {
				return false;
			}
			return predicate.test(other);
		};
		return world.getOtherEntities(entity, box, wrapped);
	}
}
