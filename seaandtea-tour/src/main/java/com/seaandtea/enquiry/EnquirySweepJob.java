package com.seaandtea.enquiry;

import lombok.RequiredArgsConstructor;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
public class EnquirySweepJob {

    private final EnquiryPlatform platform;

    @Scheduled(cron = "${enquiries.sweeper.cron:0 30 * * * *}")
    public void sweep() {
        platform.sweep();
    }
}
