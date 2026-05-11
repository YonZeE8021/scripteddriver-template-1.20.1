package com.dahuzhou.scripteddriver.entity;

import com.dahuzhou.scripteddriver.fakeplayer.ScriptedDriverFakePlayer;
import net.minecraft.entity.Entity;
import org.jetbrains.annotations.Nullable;

import java.util.UUID;

public final class ScriptedDriverGroupHelper {
	private ScriptedDriverGroupHelper() {
	}

	public static void attachGroup(Entity puller, @Nullable Entity cart, @Nullable ScriptedDriverFakePlayer fake,
			long runtimeToken) {
		UUID pullerUuid = puller.getUuid();
		UUID cartUuid = cart != null ? cart.getUuid() : null;
		UUID fakeUuid = fake != null ? fake.getUuid() : null;
		((ScriptedDriverGroupHolder) puller).scripteddriver_initDriverGroup(pullerUuid, cartUuid, fakeUuid, runtimeToken);
		if (cart != null) {
			((ScriptedDriverGroupHolder) cart).scripteddriver_initDriverGroup(pullerUuid, cartUuid, fakeUuid, runtimeToken);
		}
		if (fake != null) {
			((ScriptedDriverGroupHolder) (Entity) fake).scripteddriver_initDriverGroup(pullerUuid, cartUuid, fakeUuid, runtimeToken);
		}
	}
}
