package com.dahuzhou.scripteddriver.network;

import com.dahuzhou.scripteddriver.ScriptedDriver;
import net.minecraft.util.Identifier;

public final class BoatDriverPackets {
	public static final Identifier BOAT_SCRIPTED_S2C = new Identifier(ScriptedDriver.MOD_ID, "boat_scripted");
	/** 服务端权威船偏航（度），整合单机下不一定走 {@link net.minecraft.entity.Entity#updateTrackedPositionAndAngles}。 */
	public static final Identifier BOAT_YAW_S2C = new Identifier(ScriptedDriver.MOD_ID, "boat_yaw");

	private BoatDriverPackets() {
	}
}
