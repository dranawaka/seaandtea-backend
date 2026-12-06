package com.seaandtea.enquiry;

import com.seaandtea.entity.Message;

/**
 * Lets the legacy message endpoint attach a row to a thread
 * without the messages module depending on the tour module.
 */
public interface EnquiryBridge {
    void afterLegacyMessage(Message message);
}
