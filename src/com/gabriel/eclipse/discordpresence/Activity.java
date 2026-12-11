package com.gabriel.eclipse.discordpresence;

public record Activity(String details, String state, String imageKey, String imageText, long startEpochSeconds) {

    private static final int MIN_FIELD_LENGTH = 2;
    private static final int MAX_FIELD_LENGTH = 128;

    public Activity {
        details = normalize(details);
        state = normalize(state);
        imageText = normalize(imageText);
    }
    private static String normalize(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        String trimmed = value.strip();
        if (trimmed.length() < MIN_FIELD_LENGTH) {
            return null;
        }
        return trimmed.length() <= MAX_FIELD_LENGTH ? trimmed : trimmed.substring(0, MAX_FIELD_LENGTH);
    }
}
