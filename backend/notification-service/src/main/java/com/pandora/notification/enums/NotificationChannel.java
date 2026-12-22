package com.pandora.notification.enums;

public enum NotificationChannel {
    EMAIL,
    IN_APP,
    BOTH;

    public boolean includesEmail() {
        return this == EMAIL || this == BOTH;
    }

    public boolean includesInApp() {
        return this == IN_APP || this == BOTH;
    }
}
