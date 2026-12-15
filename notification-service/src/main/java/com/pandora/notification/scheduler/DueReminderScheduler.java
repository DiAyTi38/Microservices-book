package com.pandora.notification.scheduler;

import com.pandora.notification.common.TimeConstants;
import com.pandora.notification.enums.JobTriggerType;
import com.pandora.notification.service.DueReminderJobService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Slf4j
@Component
@RequiredArgsConstructor
public class DueReminderScheduler {

    private final DueReminderJobService dueReminderJobService;

    @Scheduled(
            cron = "${app.scheduler.due-reminder-cron:0 0 8 * * *}",
            zone = TimeConstants.VN_ZONE_ID
    )
    public void dispatchDueDateReminders() {
        log.info("Starting scheduled {} job...", DueReminderJobService.JOB_NAME);
        dueReminderJobService.runDueDateReminders(JobTriggerType.SCHEDULED);
    }
}
