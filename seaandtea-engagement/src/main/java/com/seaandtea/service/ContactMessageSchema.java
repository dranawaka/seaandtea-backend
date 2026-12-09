package com.seaandtea.service;

/**
 * Makes sure {@code contact_message} exists before the first write.
 * Liquibase is off unless {@code LIQUIBASE_ENABLED=true}, so a deploy
 * would otherwise reject every message until that flag is turned on once.
 */
public interface ContactMessageSchema {
    void ensure();
}
