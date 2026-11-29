
package com.yanderestalker;

import net.fabricmc.api.ModInitializer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public class YandereStalker implements ModInitializer {

    public static final String MOD_ID = "yandere_stalker";
    public static final Logger LOGGER =
            LoggerFactory.getLogger(MOD_ID);

    @Override
    public void onInitialize() {
        LOGGER.info("Yandere Stalker has awakened...");
    }
}
