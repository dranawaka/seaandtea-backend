package com.seaandtea.service;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

/**
 * Optional seed. Off unless {@code events.seed.enabled=true}.
 * {@code events.seed.apply=false} logs the diff and writes nothing.
 */
@Component
@Order(100)
@ConditionalOnProperty(name = "events.seed.enabled", havingValue = "true")
@RequiredArgsConstructor
@Slf4j
public class EventsSeedRunner implements ApplicationRunner {

    private final EventsSeedImporter importer;

    @Value("${events.seed.apply:false}")
    private boolean apply;

    @Override
    public void run(ApplicationArguments args) {
        try {
            importer.importSeed(apply, false);
        } catch (Exception ex) {
            log.error("Events seed failed", ex);
        }
    }
}
