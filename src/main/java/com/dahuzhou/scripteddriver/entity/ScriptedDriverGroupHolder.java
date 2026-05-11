package com.dahuzhou.scripteddriver.entity;

import org.jetbrains.annotations.Nullable;

import java.util.UUID;

/**
 * Implemented via mixin on {@link net.minecraft.entity.Entity} for scripted-driver spawn groups.
 */
public interface ScriptedDriverGroupHolder {
	void scripteddriver_initDriverGroup(UUID pullerUuid, @Nullable UUID cartUuid, @Nullable UUID fakeUuid, long runtimeToken);

	boolean scripteddriver_isManagedDriverGroupMember();

	long scripteddriver_getStoredRuntimeToken();

	UUID scripteddriver_getGroupPullerUuid();

	@Nullable
	UUID scripteddriver_getGroupCartUuid();

	@Nullable
	UUID scripteddriver_getGroupFakeUuid();
}
