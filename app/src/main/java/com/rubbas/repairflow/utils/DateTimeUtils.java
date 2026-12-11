package com.rubbas.repairflow.utils;

import com.rubbas.repairflow.config.AppConfig;

import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.Locale;

public final class DateTimeUtils {

    private DateTimeUtils() {
    }

    public static long getCurrentTimestamp() {
        return System.currentTimeMillis();
    }

    public static String formatDate(long timestamp) {
        return format(timestamp, AppConfig.DATE_FORMAT);
    }

    public static String formatTime(long timestamp) {
        return format(timestamp, AppConfig.TIME_FORMAT);
    }

    public static String formatDateTime(long timestamp) {
        return format(timestamp, AppConfig.DATE_TIME_FORMAT);
    }

    private static String format(
            long timestamp,
            String pattern
    ) {

        DateTimeFormatter formatter =
                DateTimeFormatter.ofPattern(
                        pattern,
                        Locale.getDefault()
                );

        return Instant.ofEpochMilli(timestamp)
                .atZone(ZoneId.systemDefault())
                .format(formatter);
    }

    public static boolean isExpired(long expiryTimestamp) {

        return getCurrentTimestamp() >= expiryTimestamp;
    }

    public static boolean isValidDateRange(
            long startTimestamp,
            long endTimestamp
    ) {

        return startTimestamp <= endTimestamp;
    }

}