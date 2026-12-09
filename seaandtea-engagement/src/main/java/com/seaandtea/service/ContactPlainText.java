package com.seaandtea.service;

import com.seaandtea.exception.CodedException;

import java.text.Normalizer;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Rejects contact-form text that could carry markup, script, or email-header breaks.
 */
public final class ContactPlainText {

    private static final int NAME_MAX = 120;
    private static final int EMAIL_MAX = 254;
    private static final int SUBJECT_MAX = 200;
    private static final int MESSAGE_MAX = 4000;

    private static final Pattern EMAIL = Pattern.compile(
            "^[A-Za-z0-9._%+-]+@[A-Za-z0-9](?:[A-Za-z0-9-]{0,61}[A-Za-z0-9])?(?:\\.[A-Za-z0-9](?:[A-Za-z0-9-]{0,61}[A-Za-z0-9])?)+$");
    private static final Pattern CONTROL = Pattern.compile("[\u0000-\u0008\u000B\u000C\u000E-\u001F\u007F\u2028\u2029]");
    private static final Pattern LINE_BREAK = Pattern.compile("[\\r\\n]");
    private static final Pattern BIDI = Pattern.compile("[\u202A-\u202E\u2066-\u2069]");
    private static final Pattern DANGEROUS = Pattern.compile(
            "(?i)<[\\s\u0000]*/?[\\s\u0000]*[a-z!?]|javascript\\s*:|vbscript\\s*:|data\\s*:\\s*(?:text|image|application)/|\\bon[a-z]{3,}\\s*=|&lt;[\\s\u0000]*/?[\\s\u0000]*[a-z!?]|%3c|&#x0*3c|&#0*60|expression\\s*\\(");
    private static final Pattern HEX_ENTITY = Pattern.compile("(?i)&#x([0-9a-f]{1,6});?");
    private static final Pattern DEC_ENTITY = Pattern.compile("&#([0-9]{1,7});?");
    private static final Pattern PERCENT = Pattern.compile("(?i)%([0-9a-f]{2})");

    private ContactPlainText() {
    }

    public static String name(String value) {
        return singleLine(value, "Name", NAME_MAX);
    }

    public static String email(String value) {
        String text = singleLine(value, "Email", EMAIL_MAX).toLowerCase(Locale.ROOT);
        if (!EMAIL.matcher(text).matches() || unsafe(text)) {
            throw invalid("Enter a valid email address.");
        }
        return text;
    }

    public static String subject(String value) {
        return singleLine(value, "Subject", SUBJECT_MAX);
    }

    public static String body(String value) {
        String text = required(value, "Message", MESSAGE_MAX).replace("\r\n", "\n").replace('\r', '\n');
        if (unsafe(text)) {
            throw blocked("Message");
        }
        return text;
    }

    public static boolean headerSafe(String value) {
        return value != null && !LINE_BREAK.matcher(value).find() && !CONTROL.matcher(value).find() && !unsafe(value);
    }

    private static String singleLine(String value, String label, int max) {
        String text = required(value, label, max);
        if (LINE_BREAK.matcher(text).find() || unsafe(text)) {
            throw blocked(label);
        }
        return text;
    }

    private static String required(String value, String label, int max) {
        String text = value == null ? "" : value.trim();
        if (text.isEmpty()) {
            throw invalid(label + " is required.");
        }
        if (text.length() > max) {
            throw invalid(label + " cannot exceed " + max + " characters.");
        }
        return text;
    }

    private static boolean unsafe(String text) {
        String folded = fold(text);
        return CONTROL.matcher(text).find()
                || CONTROL.matcher(folded).find()
                || BIDI.matcher(text).find()
                || BIDI.matcher(folded).find()
                || DANGEROUS.matcher(text).find()
                || DANGEROUS.matcher(folded).find();
    }

    private static String fold(String text) {
        String normalized = Normalizer.normalize(text, Normalizer.Form.NFKC)
                .replaceAll("[\u200B-\u200D\uFEFF]", "");
        String entities = replaceCodes(replaceCodes(normalized, HEX_ENTITY, 16), DEC_ENTITY, 10)
                .replaceAll("(?i)&lt;", "<")
                .replaceAll("(?i)&gt;", ">")
                .replaceAll("(?i)&amp;", "&");
        return replaceCodes(entities, PERCENT, 16);
    }

    private static String replaceCodes(String text, Pattern pattern, int radix) {
        Matcher matcher = pattern.matcher(text);
        StringBuilder out = new StringBuilder();
        while (matcher.find()) {
            int code;
            try {
                code = Integer.parseInt(matcher.group(1), radix);
            } catch (NumberFormatException ex) {
                code = -1;
            }
            boolean usable = code >= 0 && code <= 0x10FFFF && !(code >= 0xD800 && code <= 0xDFFF);
            String replacement = usable ? Character.toString(code) : "";
            matcher.appendReplacement(out, Matcher.quoteReplacement(replacement));
        }
        matcher.appendTail(out);
        return out.toString();
    }

    private static CodedException blocked(String label) {
        return invalid(label + " cannot include scripts, code, or unexpected characters.");
    }

    private static CodedException invalid(String message) {
        return new CodedException(400, "INVALID_INPUT", message);
    }
}
