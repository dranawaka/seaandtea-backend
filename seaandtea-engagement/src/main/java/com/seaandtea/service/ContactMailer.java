package com.seaandtea.service;

import com.seaandtea.entity.ContactMessage;

/**
 * Delivers a website contact message to the Sea &amp; Tea inbox.
 * Returns false when mail is not configured or the provider rejects it.
 * The message is still stored either way.
 */
public interface ContactMailer {
    boolean send(ContactMessage message);
}
