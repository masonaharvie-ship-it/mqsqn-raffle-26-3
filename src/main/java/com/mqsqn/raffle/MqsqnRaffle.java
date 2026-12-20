package com.mqsqn.raffle;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** Client-only mod; the shared class just holds the logger. */
public final class MqsqnRaffle {
    public static final String MOD_ID = "mqsqn-raffle";
    public static final Logger LOGGER = LoggerFactory.getLogger(MOD_ID);

    private MqsqnRaffle() {}
}
