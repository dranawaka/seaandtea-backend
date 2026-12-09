package com.seaandtea.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.seaandtea.entity.AppSetting;
import com.seaandtea.exception.CodedException;
import com.seaandtea.repository.AppSettingRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Pattern;

@Service
@RequiredArgsConstructor
public class SiteContactService {

    static final String KEY = "site.contact";
    static final String DEFAULT_EMAIL = "info@seaandtea.com";
    private static final int MAX_ITEMS = 6;
    private static final int MAX_ADDRESS = 400;
    private static final Pattern EMAIL = Pattern.compile("^[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\\.[A-Za-z]{2,}$");
    private static final Pattern PHONE = Pattern.compile("^[0-9+()\\-. ]{6,40}$");

    private final AppSettingRepository settings;
    private final ObjectMapper json;

    @Transactional(readOnly = true)
    public Map<String, Object> publicDetails() {
        return toPublic(read());
    }

    @Transactional(readOnly = true)
    public Map<String, Object> adminDetails() {
        return toAdmin(read());
    }

    @Transactional
    public Map<String, Object> save(Map<String, Object> body, Long adminId) {
        Stored stored = normalize(body == null ? Map.of() : body, true);
        AppSetting row = settings.findById(KEY).orElseGet(() -> AppSetting.builder().settingKey(KEY).build());
        try {
            row.setValueJson(json.writeValueAsString(toAdmin(stored)));
        } catch (JsonProcessingException exception) {
            throw new CodedException(500, "CONTACT_DETAILS", "Could not save contact details.");
        }
        row.setUpdatedBy(adminId);
        row.setUpdatedAt(LocalDateTime.now());
        settings.save(row);
        return toAdmin(stored);
    }

    private Stored read() {
        return settings.findById(KEY)
                .map(AppSetting::getValueJson)
                .filter(value -> value != null && !value.isBlank())
                .map(this::parse)
                .orElseGet(this::defaults);
    }

    private Stored parse(String raw) {
        try {
            JsonNode node = json.readTree(raw);
            Map<String, Object> body = json.convertValue(node, new TypeReference<>() { });
            return normalize(body, false);
        } catch (Exception exception) {
            return defaults();
        }
    }

    private Stored defaults() {
        Stored stored = new Stored();
        stored.emails.add(new Item(DEFAULT_EMAIL, true));
        stored.address = new Item("", false);
        return stored;
    }

    private Stored normalize(Map<String, Object> body, boolean strict) {
        Stored stored = new Stored();
        stored.emails.addAll(items(body.get("emails"), true, strict, "email address"));
        stored.phones.addAll(items(body.get("phones"), false, strict, "phone number"));
        stored.address = address(body.get("address"), strict);
        return stored;
    }

    private List<Item> items(Object raw, boolean email, boolean strict, String label) {
        if (raw == null) {
            return List.of();
        }
        if (!(raw instanceof List<?> list)) {
            if (!strict) {
                return List.of();
            }
            throw new CodedException(400, "CONTACT_DETAILS", "Enter each " + label + " in a list.");
        }
        if (list.size() > MAX_ITEMS) {
            throw new CodedException(400, "CONTACT_DETAILS", "You can list up to " + MAX_ITEMS + " " + label + "s.");
        }
        List<Item> items = new ArrayList<>();
        for (Object entry : list) {
            String value = textOf(entry);
            boolean visible = visibleOf(entry, true);
            String cleaned = email ? cleanEmail(value, strict) : cleanPhone(value, strict);
            if (cleaned.isEmpty()) {
                continue;
            }
            if (email && items.stream().anyMatch(item -> item.value.equalsIgnoreCase(cleaned))) {
                continue;
            }
            items.add(new Item(cleaned, visible));
        }
        return items;
    }

    private Item address(Object raw, boolean strict) {
        String value = textOf(raw);
        boolean visible = raw instanceof Map<?, ?> ? visibleOf(raw, false) : !value.isBlank();
        String cleaned = cleanAddress(value, strict);
        if (cleaned.isEmpty()) {
            return new Item("", false);
        }
        return new Item(cleaned, visible);
    }

    private String textOf(Object entry) {
        if (entry instanceof String text) {
            return text;
        }
        if (entry instanceof Map<?, ?> map && map.get("value") != null) {
            return String.valueOf(map.get("value"));
        }
        return "";
    }

    private boolean visibleOf(Object entry, boolean fallback) {
        if (entry instanceof Map<?, ?> map && map.get("visible") instanceof Boolean flag) {
            return flag;
        }
        return fallback;
    }

    private String cleanEmail(String value, boolean strict) {
        String email = value == null ? "" : value.trim().toLowerCase(Locale.ROOT);
        if (email.isEmpty()) {
            return "";
        }
        if (!EMAIL.matcher(email).matches() || email.length() > 254) {
            if (!strict) {
                return "";
            }
            throw new CodedException(400, "CONTACT_DETAILS", "Enter a valid email address.");
        }
        return email;
    }

    private String cleanPhone(String value, boolean strict) {
        String phone = value == null ? "" : value.trim().replaceAll("\\s+", " ");
        if (phone.isEmpty()) {
            return "";
        }
        int digits = phone.replaceAll("\\D", "").length();
        if (digits < 6 || !PHONE.matcher(phone).matches()) {
            if (!strict) {
                return "";
            }
            throw new CodedException(400, "CONTACT_DETAILS", "Enter a phone number with at least 6 digits.");
        }
        return phone;
    }

    private String cleanAddress(String value, boolean strict) {
        String address = value == null ? "" : value.replace("\r\n", "\n").replace('\r', '\n').trim();
        if (address.length() > MAX_ADDRESS) {
            if (!strict) {
                return address.substring(0, MAX_ADDRESS).trim();
            }
            throw new CodedException(400, "CONTACT_DETAILS", "The address must be " + MAX_ADDRESS + " characters or fewer.");
        }
        return address;
    }

    private Map<String, Object> toPublic(Stored stored) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("emails", stored.emails.stream().filter(Item::visible).map(Item::value).toList());
        body.put("phones", stored.phones.stream().filter(Item::visible).map(Item::value).toList());
        body.put("address", stored.address.visible() ? stored.address.value() : "");
        return body;
    }

    private Map<String, Object> toAdmin(Stored stored) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("emails", stored.emails.stream().map(this::itemMap).toList());
        body.put("phones", stored.phones.stream().map(this::itemMap).toList());
        body.put("address", itemMap(stored.address));
        return body;
    }

    private Map<String, Object> itemMap(Item item) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("value", item.value());
        body.put("visible", item.visible());
        return body;
    }

    private static final class Stored {
        private final List<Item> emails = new ArrayList<>();
        private final List<Item> phones = new ArrayList<>();
        private Item address = new Item("", false);
    }

    private record Item(String value, boolean visible) {
    }
}
