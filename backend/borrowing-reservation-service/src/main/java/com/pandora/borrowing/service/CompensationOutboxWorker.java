package com.pandora.borrowing.service;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Slf4j
@Component
@RequiredArgsConstructor
@ConditionalOnProperty(name = "app.compensation.enabled", havingValue = "true", matchIfMissing = true)
public class CompensationOutboxWorker {

    private final CompensationOutboxService compensationOutboxService;

    @Scheduled(fixedDelayString = "${app.compensation.poll-interval-ms:30000}")
    public void pollAndRetry() {
        try {
            int processed = compensationOutboxService.processDueTasks();
            if (processed > 0) {
                log.info("CompensationOutboxWorker processed {} due compensation task(s)", processed);
            }
        } catch (Exception ex) {
            log.error("CompensationOutboxWorker cycle failed: {}", ex.getMessage(), ex);
        }
    }
}
