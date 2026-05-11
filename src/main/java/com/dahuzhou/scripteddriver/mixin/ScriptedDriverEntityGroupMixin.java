package com.dahuzhou.scripteddriver.mixin;

import com.dahuzhou.scripteddriver.entity.ScriptedDriverGroupHolder;
import net.minecraft.entity.Entity;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.nbt.NbtElement;
import org.jetbrains.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.UUID;

@Mixin(Entity.class)
public abstract class ScriptedDriverEntityGroupMixin implements ScriptedDriverGroupHolder {
	private static final String NBT_KEY = "ScriptedDriver";

	@Unique
	private boolean scripteddriver$groupManaged;
	@Unique
	private long scripteddriver$groupToken;
	@Unique
	private UUID scripteddriver$groupPuller;
	@Unique
	@Nullable
	private UUID scripteddriver$groupCart;
	@Unique
	@Nullable
	private UUID scripteddriver$groupFake;

	@Override
	public void scripteddriver_initDriverGroup(UUID pullerUuid, @Nullable UUID cartUuid, @Nullable UUID fakeUuid,
			long runtimeToken) {
		this.scripteddriver$groupManaged = true;
		this.scripteddriver$groupPuller = pullerUuid;
		this.scripteddriver$groupCart = cartUuid;
		this.scripteddriver$groupFake = fakeUuid;
		this.scripteddriver$groupToken = runtimeToken;
	}

	@Override
	public boolean scripteddriver_isManagedDriverGroupMember() {
		return scripteddriver$groupManaged;
	}

	@Override
	public long scripteddriver_getStoredRuntimeToken() {
		return scripteddriver$groupToken;
	}

	@Override
	public UUID scripteddriver_getGroupPullerUuid() {
		return scripteddriver$groupPuller;
	}

	@Override
	@Nullable
	public UUID scripteddriver_getGroupCartUuid() {
		return scripteddriver$groupCart;
	}

	@Override
	@Nullable
	public UUID scripteddriver_getGroupFakeUuid() {
		return scripteddriver$groupFake;
	}

	@Inject(method = "writeNbt", at = @At("RETURN"))
	private void scripteddriver$writeGroupNbt(NbtCompound nbt, CallbackInfoReturnable<NbtCompound> cir) {
		if (!scripteddriver$groupManaged) {
			return;
		}
		NbtCompound sub = new NbtCompound();
		sub.putBoolean("Managed", true);
		sub.putLong("Token", scripteddriver$groupToken);
		sub.putUuid("Puller", scripteddriver$groupPuller);
		if (scripteddriver$groupCart != null) {
			sub.putUuid("Cart", scripteddriver$groupCart);
		}
		if (scripteddriver$groupFake != null) {
			sub.putUuid("Fake", scripteddriver$groupFake);
		}
		nbt.put(NBT_KEY, sub);
	}

	@Inject(method = "readNbt", at = @At("RETURN"))
	private void scripteddriver$readGroupNbt(NbtCompound nbt, CallbackInfo ci) {
		if (!nbt.contains(NBT_KEY, NbtElement.COMPOUND_TYPE)) {
			return;
		}
		NbtCompound sub = nbt.getCompound(NBT_KEY);
		if (!sub.getBoolean("Managed")) {
			return;
		}
		scripteddriver$groupManaged = true;
		scripteddriver$groupToken = sub.getLong("Token");
		scripteddriver$groupPuller = sub.getUuid("Puller");
		scripteddriver$groupCart = sub.contains("Cart") ? sub.getUuid("Cart") : null;
		scripteddriver$groupFake = sub.contains("Fake") ? sub.getUuid("Fake") : null;
	}
}
