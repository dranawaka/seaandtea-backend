package com.seaandtea.enquiry;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Flags contact details and scam wording in a chat message.
 * It never blocks or rewrites the text.
 */
public final class ContactDetector {

    public static final String PHONE = "PHONE";
    public static final String EMAIL = "EMAIL";
    public static final String LINK = "LINK";
    public static final String HANDLE = "HANDLE";
    public static final String SCAM_WORD = "SCAM_WORD";

    private static final Pattern REFERENCE = Pattern.compile("\\bSAT-[A-Z0-9]{6}\\b", Pattern.CASE_INSENSITIVE);
    private static final Pattern ISO_DATE = Pattern.compile("\\b\\d{4}-\\d{2}-\\d{2}\\b");
    private static final Pattern WRITTEN_DATE = Pattern.compile(
            "\\b\\d{1,2}\\s+(jan|feb|mar|apr|may|jun|jul|aug|sep|oct|nov|dec)[a-z]*\\s+\\d{4}\\b",
            Pattern.CASE_INSENSITIVE);
    private static final Pattern MONEY = Pattern.compile(
            "(?i)(?:usd|lkr|eur|gbp|rs\\.?|\\$)\\s*\\d{1,6}(?:[.,]\\d{1,2})?|\\d{1,6}(?:[.,]\\d{1,2})?\\s*(?:usd|lkr|eur|gbp)");
    private static final Pattern FLIGHT = Pattern.compile("\\b[A-Z]{2}\\s?\\d{2,4}\\b");
    private static final Pattern EMAIL_PATTERN = Pattern.compile(
            "(?i)[a-z0-9._%+-]+\\s*(?:@|\\(\\s*at\\s*\\)|\\bat\\b)\\s*[a-z0-9.-]+\\s*(?:\\.|\\(\\s*dot\\s*\\)|\\bdot\\b)\\s*[a-z]{2,}");
    private static final Pattern LINK_PATTERN = Pattern.compile(
            "(?i)(https?://\\S+|www\\.\\S+|\\bwa\\.me/\\S+|\\bt\\.me/\\S+|\\b[a-z0-9-]+\\.(?:com|lk|net|org|io)\\b)");
    private static final Pattern HANDLE_PATTERN = Pattern.compile("(?i)(?<![\\w.])@[a-z0-9_]{3,}\\b|\\b(?:whatsapp|viber|telegram|instagram)\\b");
    private static final Pattern SCAM = Pattern.compile(
            "(?i)western union|gift card|\\bcrypto\\b|pay to my personal|bank transfer now");
    private static final Pattern PHONE_RUN = Pattern.compile("(?<![A-Za-z])\\+?[\\d][\\d\\s().-]{5,}\\d");

    private ContactDetector() {
    }

    public static List<String> flags(String raw) {
        return flags(raw, null);
    }

    public static List<String> flags(String raw, String reference) {
        List<String> found = new ArrayList<>();
        if (raw == null || raw.isBlank()) {
            return found;
        }
        String text = raw;
        if (reference != null && !reference.isBlank()) {
            text = text.replace(reference, " ");
        }
        text = REFERENCE.matcher(text).replaceAll(" ");
        if (SCAM.matcher(text).find()) {
            found.add(SCAM_WORD);
        }
        if (EMAIL_PATTERN.matcher(text).find()) {
            found.add(EMAIL);
        }
        if (LINK_PATTERN.matcher(text).find()) {
            found.add(LINK);
        }
        if (HANDLE_PATTERN.matcher(text).find()) {
            found.add(HANDLE);
        }
        String withoutSafeNumbers = ISO_DATE.matcher(text).replaceAll(" ");
        withoutSafeNumbers = WRITTEN_DATE.matcher(withoutSafeNumbers).replaceAll(" ");
        withoutSafeNumbers = MONEY.matcher(withoutSafeNumbers).replaceAll(" ");
        withoutSafeNumbers = FLIGHT.matcher(withoutSafeNumbers).replaceAll(" ");
        if (hasPhone(withoutSafeNumbers)) {
            found.add(PHONE);
        }
        return found;
    }

    private static boolean hasPhone(String text) {
        Matcher matcher = PHONE_RUN.matcher(text);
        while (matcher.find()) {
            String run = matcher.group();
            int digits = 0;
            for (int i = 0; i < run.length(); i++) {
                if (Character.isDigit(run.charAt(i))) {
                    digits++;
                }
            }
            if (digits >= 7) {
                return true;
            }
        }
        return false;
    }

    public static String join(List<String> flags) {
        return String.join(",", flags).toLowerCase(Locale.ROOT);
    }
}
