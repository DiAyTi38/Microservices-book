package com.pandora.borrowing.service;

public final class BorrowingConstants {

    private BorrowingConstants() {
    }

    public static final int LOAN_DURATION_DAYS = 14;
    public static final int MAX_ACTIVE_LOANS = 5;
    public static final int MAX_RENEWALS = 2;
    public static final int RENEW_EXTENSION_DAYS = 14;
    public static final int GRACE_PERIOD_DAYS = 3;
    public static final int CARD_LOCK_THRESHOLD_DAYS = 4;
    public static final long DAILY_FINE_RATE = 5_000L;
    public static final long MAX_FINE_DAYS = 90L;
    public static final long MAX_FINE_CAP = MAX_FINE_DAYS * DAILY_FINE_RATE;
    public static final int DUE_SOON_REMINDER_DAYS = 2;
    public static final long DEFAULT_LOST_BOOK_REPLACEMENT_FEE = 150_000L;

    public static final String COPY_STATUS_AVAILABLE = "AVAILABLE";
    public static final String COPY_STATUS_BORROWED = "BORROWED";
    public static final String COPY_STATUS_LOST = "LOST";

    public static final String NOTIF_TYPE_LOAN_CHECKOUT = "LOAN_CHECKOUT";
    public static final String NOTIF_TYPE_LOAN_RENEWED = "LOAN_RENEWED";
    public static final String NOTIF_CHANNEL_BOTH = "BOTH";
}
