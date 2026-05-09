package com.dahuzhou.scripteddriver;

import com.dahuzhou.scripteddriver.command.ScriptedDriverCommands;
import com.dahuzhou.scripteddriver.driver.DriverManager;
import net.fabricmc.api.ModInitializer;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public class ScriptedDriver implements ModInitializer {
	public static final String MOD_ID = "scripteddriver";

	public static final Logger LOGGER = LoggerFactory.getLogger(MOD_ID);

	@Override
	public void onInitialize() {
		DriverManager.get().register();
		ScriptedDriverCommands.register();
		LOGGER.info("ScriptedDriver loaded");
	}
}
