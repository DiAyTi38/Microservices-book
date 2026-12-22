package com.pandora.fine.common;

import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneId;

public final class TimeConstants {

    public static final String VN_ZONE_ID = "Asia/Ho_Chi_Minh";
    public static final ZoneId VN_ZONE = ZoneId.of(VN_ZONE_ID);

    private TimeConstants() {
    }

    public static LocalDate today() {
        return LocalDate.now(VN_ZONE);
    }

    public static OffsetDateTime now() {
        return OffsetDateTime.now(VN_ZONE);
    }
}
