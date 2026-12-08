package com.seaandtea.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.seaandtea.config.CatalogCaching.EvictCatalog;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.seaandtea.entity.DateStatus;
import com.seaandtea.entity.Destination;
import com.seaandtea.entity.DestinationRegion;
import com.seaandtea.entity.Event;
import com.seaandtea.entity.EventOccurrence;
import com.seaandtea.entity.EventSource;
import com.seaandtea.entity.EventType;
import com.seaandtea.entity.OrganizerType;
import com.seaandtea.entity.RecurrenceType;
import com.seaandtea.entity.SourceKind;
import com.seaandtea.entity.ThingStatus;
import com.seaandtea.entity.Tradition;
import com.seaandtea.repository.DestinationRepository;
import com.seaandtea.repository.EventRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * Applies {@code seed/events-seed.json}. Dry-run by default: pass {@code apply=true} to write.
 * Enrichments fill only empty fields and never change existing dates, statuses, or sources.
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class EventsSeedImporter {

    private final ObjectMapper objectMapper;
    private final EventRepository events;
    private final DestinationRepository destinations;

    @EvictCatalog
    @Transactional
    public List<String> importSeed(boolean apply, boolean force) throws Exception {
        JsonNode root = objectMapper.readTree(new ClassPathResource("seed/events-seed.json").getInputStream());
        List<String> diff = new ArrayList<>();
        for (JsonNode node : root.withArray("enrichments")) {
            enrich(node, apply, force, diff);
        }
        for (JsonNode node : root.withArray("newEvents")) {
            create(node, apply, diff);
        }
        if (diff.isEmpty()) {
            diff.add("no changes");
        }
        log.info("Events seed {}:\n{}", apply ? "applied" : "dry-run", String.join("\n", diff));
        return diff;
    }

    private void enrich(JsonNode node, boolean apply, boolean force, List<String> diff) {
        String slug = text(node, "slug");
        Event event = events.findBySlug(slug).orElse(null);
        if (event == null) {
            diff.add("skip enrichment " + slug + " (event not found)");
            return;
        }
        List<String> fields = new ArrayList<>();
        fillText(fields, "organizerName", event.getOrganizerName(), text(node, "organizerName"), force,
                event::setOrganizerName);
        fillEnum(fields, "organizerType", event.getOrganizerType(), text(node, "organizerType"), force,
                value -> event.setOrganizerType(OrganizerType.valueOf(value)));
        fillText(fields, "organizerUrl", event.getOrganizerUrl(), text(node, "organizerUrl"), force, event::setOrganizerUrl);
        fillText(fields, "venueAddress", event.getVenueAddress(), text(node, "venueAddress"), force, event::setVenueAddress);
        fillText(fields, "mapQuery", event.getMapQuery(), text(node, "mapQuery"), force, event::setMapQuery);
        fillText(fields, "priceNote", event.getPriceNote(), text(node, "priceNote"), force, event::setPriceNote);
        if ((force || event.getFree() == null) && node.has("free") && !node.get("free").isNull()) {
            event.setFree(node.get("free").asBoolean());
            fields.add("free");
        }
        if ((force || event.getIslandWide() == null) && node.has("islandWide") && !node.get("islandWide").isNull()) {
            event.setIslandWide(node.get("islandWide").asBoolean());
            fields.add("islandWide");
        }
        if ((force || event.getTags() == null || event.getTags().isEmpty()) && node.has("tags")) {
            Set<String> tags = new LinkedHashSet<>();
            node.get("tags").forEach(tag -> tags.add(tag.asText()));
            event.getTags().clear();
            event.getTags().addAll(tags);
            fields.add("tags");
        }
        if ((force || event.getNeedsVerification() == null || event.getNeedsVerification().isBlank())
                && node.has("needsVerification")) {
            event.setNeedsVerification(join(node.get("needsVerification")));
            fields.add("needsVerification");
        }
        if (node.has("ticketUrl") && !node.get("ticketUrl").isNull()) {
            String ticket = node.get("ticketUrl").asText();
            for (EventOccurrence occurrence : event.getOccurrences()) {
                if (force || occurrence.getTicketUrl() == null || occurrence.getTicketUrl().isBlank()) {
                    occurrence.setTicketUrl(ticket);
                    fields.add("occurrence.ticketUrl");
                }
            }
        }
        if (fields.isEmpty()) {
            return;
        }
        diff.add("enrich " + slug + ": " + String.join(", ", fields));
        if (apply) {
            event.setPreserveTimestamps(true);
            events.save(event);
        }
    }

    private void create(JsonNode node, boolean apply, List<String> diff) {
        String slug = text(node, "slug");
        if (events.findBySlug(slug).isPresent()) {
            return;
        }
        ThingStatus status = ThingStatus.valueOf(text(node, "status") == null ? "DRAFT" : text(node, "status"));
        if (status == ThingStatus.PUBLISHED && !node.has("sources")) {
            status = ThingStatus.DRAFT;
        }
        diff.add("create " + slug + " " + status);
        if (!apply) {
            return;
        }
        String destinationSlug = text(node, "destinationSlug");
        Destination destination = destinations.findBySlug(destinationSlug).orElse(null);
        if (destination == null && text(node, "destinationName") != null) {
            destination = new Destination();
            destination.setSlug(destinationSlug);
            destination.setName(text(node, "destinationName"));
            destination.setRegion(DestinationRegion.WEST_COAST);
            destination.setActive(true);
            destination = destinations.save(destination);
            diff.add("create destination " + destinationSlug);
        }
        if (destination == null) {
            diff.add("skip " + slug + " (unknown destination " + destinationSlug + ")");
            return;
        }
        Event event = new Event();
        event.setSlug(slug);
        event.setName(text(node, "name"));
        event.setType(EventType.valueOf(text(node, "type")));
        event.setTradition(Tradition.valueOf(text(node, "tradition")));
        event.setRecurrenceType(RecurrenceType.valueOf(text(node, "recurrenceType")));
        event.setTypicalStartMonth(intOrNull(node, "typicalStartMonth"));
        event.setTypicalEndMonth(intOrNull(node, "typicalEndMonth"));
        event.setDestination(destination);
        event.setVenueName(text(node, "venueName"));
        event.setVenueAddress(text(node, "venueAddress"));
        event.setMapQuery(text(node, "mapQuery"));
        event.setSummary(text(node, "summary"));
        event.setDescription(text(node, "description"));
        event.setOrganizerName(text(node, "organizerName"));
        if (text(node, "organizerType") != null) {
            event.setOrganizerType(OrganizerType.valueOf(text(node, "organizerType")));
        }
        event.setOrganizerUrl(text(node, "organizerUrl"));
        event.setPriceNote(text(node, "priceNote"));
        event.setPriceFrom(decimal(node, "priceFrom"));
        event.setPriceCurrency(text(node, "priceCurrency"));
        event.setHeroImageUrl(text(node, "heroImageUrl"));
        event.setHeroImageAlt(text(node, "heroImageAlt"));
        event.setHeroImageCredit(text(node, "heroImageCredit"));
        if (node.has("free") && !node.get("free").isNull()) {
            event.setFree(node.get("free").asBoolean());
        }
        if (node.has("islandWide") && !node.get("islandWide").isNull()) {
            event.setIslandWide(node.get("islandWide").asBoolean());
        }
        event.setTimezone("Asia/Colombo");
        if (node.has("tags")) {
            node.get("tags").forEach(tag -> event.getTags().add(tag.asText()));
        }
        if (node.has("needsVerification")) {
            event.setNeedsVerification(join(node.get("needsVerification")));
        }
        event.setStatus(status);
        if (node.has("occurrences")) {
            for (JsonNode item : node.get("occurrences")) {
                EventOccurrence occurrence = new EventOccurrence();
                occurrence.setEvent(event);
                occurrence.setYear(item.path("year").asInt());
                occurrence.setStartDate(date(item, "startDate"));
                occurrence.setEndDate(date(item, "endDate"));
                occurrence.setStartTime(time(item, "startTime"));
                occurrence.setEndTime(time(item, "endTime"));
                occurrence.setTimeNote(text(item, "timeNote"));
                occurrence.setDateStatus(DateStatus.valueOf(item.path("dateStatus").asText("EXPECTED")));
                occurrence.setStatusSourceUrl(text(item, "statusSourceUrl"));
                occurrence.setNotes(text(item, "notes"));
                occurrence.setTicketNote(text(item, "ticketNote"));
                occurrence.setTicketUrl(text(item, "ticketUrl") != null ? text(item, "ticketUrl") : text(node, "ticketUrl"));
                occurrence.setSourceCheckedAt(LocalDateTime.of(2026, 12, 7, 0, 0));
                event.getOccurrences().add(occurrence);
            }
        }
        if (node.has("sources")) {
            for (JsonNode item : node.get("sources")) {
                if (text(item, "url") == null) {
                    continue;
                }
                EventSource source = new EventSource();
                source.setEvent(event);
                source.setUrl(text(item, "url"));
                source.setLabel(text(item, "label"));
                source.setKind(SourceKind.valueOf(text(item, "kind")));
                source.setAccessedAt(LocalDateTime.of(2026, 12, 7, 0, 0));
                event.getSources().add(source);
            }
        }
        if (node.has("linkedActivitySlugs") && node.get("linkedActivitySlugs").size() > 0) {
            log.info("Skipped linkedActivitySlugs for {} (no event-activity relation)", slug);
        }
        events.save(event);
    }

    private void fillText(List<String> fields, String name, String current, String incoming, boolean force,
                           java.util.function.Consumer<String> setter) {
        if (incoming == null) {
            return;
        }
        if (force || current == null || current.isBlank()) {
            setter.accept(incoming);
            fields.add(name);
        }
    }

    private void fillEnum(List<String> fields, String name, Object current, String incoming, boolean force,
                           java.util.function.Consumer<String> setter) {
        if (incoming == null) {
            return;
        }
        if (force || current == null) {
            setter.accept(incoming);
            fields.add(name);
        }
    }

    private String join(JsonNode node) {
        List<String> lines = new ArrayList<>();
        node.forEach(item -> lines.add(item.asText()));
        return String.join("\n", lines);
    }

    private String text(JsonNode node, String field) {
        JsonNode value = node.get(field);
        if (value == null || value.isNull()) {
            return null;
        }
        String text = value.asText();
        return text.isBlank() ? null : text;
    }

    private Integer intOrNull(JsonNode node, String field) {
        return node.has(field) && !node.get(field).isNull() ? node.get(field).asInt() : null;
    }

    private LocalDate date(JsonNode node, String field) {
        String value = text(node, field);
        return value == null ? null : LocalDate.parse(value);
    }

    private LocalTime time(JsonNode node, String field) {
        String value = text(node, field);
        return value == null ? null : LocalTime.parse(value.length() == 5 ? value + ":00" : value);
    }

    @SuppressWarnings("unused")
    private BigDecimal decimal(JsonNode node, String field) {
        return node.has(field) && !node.get(field).isNull() ? node.get(field).decimalValue() : null;
    }
}
