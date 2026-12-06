package com.seaandtea.enquiry;

/**
 * Mail is not sent in this release. The outbox still records each notice
 * so a later provider can deliver the same rows.
 */
public class NoopMailSender {
    public void accept(String template) {
        // Intentionally does not open a socket or read SMTP settings.
    }
}
