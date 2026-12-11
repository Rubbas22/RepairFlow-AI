package com.rubbas.repairflow.utils;

import android.util.Patterns;

import com.rubbas.repairflow.config.AppConfig;

public final class ValidationUtils {

    private ValidationUtils() {
    }

    public static boolean isEmpty(String value) {
        return value == null || value.trim().isEmpty();
    }

    public static boolean isValidName(String name) {

        if (isEmpty(name)) {
            return false;
        }

        String cleanedName = name.trim();

        return cleanedName.length() >= 2
                && cleanedName.length() <= AppConfig.MAX_NAME_LENGTH
                && cleanedName.matches(
                "[\\p{L}\\p{M} .'-]+"
        )
                && cleanedName.matches(".*\\p{L}.*");
    }

    public static boolean isValidEmail(String email) {

        return !isEmpty(email)
                && Patterns.EMAIL_ADDRESS
                .matcher(email.trim())
                .matches();
    }

    public static boolean isValidPassword(String password) {

        return password != null
                && !password.trim().isEmpty()
                && password.length() >= 8;
    }

    public static boolean passwordsMatch(
            String password,
            String confirmPassword
    ) {

        return password != null
                && password.equals(confirmPassword);
    }

    public static boolean isValidPhone(String phone) {

        if (isEmpty(phone)) {
            return false;
        }

        String cleanedPhone = phone.replaceAll("[\\s()-]", "");

        return cleanedPhone.matches("\\+?[0-9]{7,15}");
    }

    public static boolean isValidDescription(String description) {

        return !isEmpty(description)
                && description.trim().length()
                <= AppConfig.MAX_REPAIR_DESCRIPTION_LENGTH;
    }

    public static boolean isValidQuantity(int quantity) {
        return quantity > 0;
    }

    public static boolean isValidStock(int quantity) {
        return quantity >= 0;
    }

    public static boolean isValidAmount(long amountInMinorUnits) {
        return amountInMinorUnits >= 0;
    }

    public static boolean isValidChatMessage(String message) {

        return !isEmpty(message)
                && message.trim().length()
                <= AppConfig.MAX_CHAT_MESSAGE_LENGTH;
    }

}