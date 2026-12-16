package com.pandora.fine.config;

import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;

@Getter
@Setter
@ConfigurationProperties(prefix = "app.fine")
public class FineProperties {

    private int gracePeriodDays = 3;
    private int cardLockThresholdDays = 4;
    private long dailyRate = 5_000L;
    private int maxFineDays = 90;
    private long maxFineCap = 450_000L;
    private String scanCron = "0 0 0 * * *";
}
