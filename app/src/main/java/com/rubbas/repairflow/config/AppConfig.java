package com.rubbas.repairflow.config;

public final class AppConfig {

    private AppConfig() {
        // Prevent unnecessary object creation.
    }

    // Application identity
    public static final String APP_NAME = "RepairFlow AI";
    public static final String APP_TAGLINE =
            "Smarter Repairs. Better Service.";

    // List configuration
    public static final int DEFAULT_PAGE_SIZE = 25;
    public static final int SEARCH_DEBOUNCE_MS = 300;

    // Repair ticket configuration
    public static final String REPAIR_TICKET_PREFIX = "RF";

    // Input configuration
    public static final int MAX_NAME_LENGTH = 100;
    public static final int MAX_REPAIR_DESCRIPTION_LENGTH = 2000;
    public static final int MAX_NOTES_LENGTH = 2000;

    // AI chatbot configuration
    public static final int MAX_CHAT_MESSAGE_LENGTH = 500;
    public static final int MAX_CHAT_HISTORY_MESSAGES = 50;

    // Date and time display
    public static final String DATE_FORMAT = "dd MMM yyyy";
    public static final String TIME_FORMAT = "hh:mm a";
    public static final String DATE_TIME_FORMAT =
            "dd MMM yyyy, hh:mm a";

    // UI configuration
    public static final long ANIMATION_DURATION_MS = 300L;

}
