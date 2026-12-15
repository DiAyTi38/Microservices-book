package com.pandora.fine.scheduler;

import com.pandora.fine.common.TimeConstants;
import com.pandora.fine.enums.JobTriggerType;
import com.pandora.fine.service.OverdueScanService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Slf4j
@Component
@RequiredArgsConstructor
public class OverdueFineScheduler {

    private final OverdueScanService overdueScanService;

    @Scheduled(cron = "${app.fine.scan-cron:0 0 0 * * *}", zone = TimeConstants.VN_ZONE_ID)
    public void scanOverdueLoansAtMidnight() {
        log.info("Starting scheduled {} at midnight ({})", OverdueScanService.JOB_NAME, TimeConstants.VN_ZONE_ID);
        overdueScanService.runOverdueScan(JobTriggerType.SCHEDULED);
    }
}
