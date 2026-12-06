package com.seaandtea.enquiry;

import com.seaandtea.entity.*;
import com.seaandtea.exception.CodedException;
import com.seaandtea.exception.ResourceNotFoundException;
import com.seaandtea.repository.*;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Service
@RequiredArgsConstructor
public class EnquiryAdminService {

    private final BookingRepository bookings;
    private final BookingAdminNoteRepository notes;
    private final BookingEventRepository events;
    private final ConversationReportRepository reports;
    private final ReportExcerptRepository excerpts;
    private final ConversationRepository conversations;
    private final MessageRepository messages;
    private final AuditEventRepository audits;
    private final UserRepository users;
    private final EnquiryPlatform platform;

    @Transactional(readOnly = true)
    public Page<Map<String, Object>> page(int page, int size, String status) {
        List<Booking> rows = bookings.findAll().stream()
                .filter(booking -> status == null || status.isBlank() || booking.getStatus().name().equalsIgnoreCase(status))
                .toList();
        int from = Math.min(page * size, rows.size());
        int to = Math.min(from + size, rows.size());
        List<Map<String, Object>> slice = new ArrayList<>();
        for (Booking booking : rows.subList(from, to)) {
            slice.add(meta(booking));
        }
        return new PageImpl<>(slice, PageRequest.of(page, size), rows.size());
    }

    @Transactional(readOnly = true)
    public Map<String, Object> detail(Long id) {
        Booking booking = bookings.findById(id).orElseThrow(() -> new ResourceNotFoundException("Booking", id));
        Map<String, Object> body = meta(booking);
        body.put("events", events.findByBookingIdOrderByCreatedAtAsc(id).stream().map(event -> {
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("type", event.getType());
            row.put("from", event.getFromStatus());
            row.put("to", event.getToStatus());
            row.put("at", event.getCreatedAt());
            return row;
        }).toList());
        body.put("notes", notes.findByBookingIdOrderByCreatedAtAsc(id).stream().map(note -> {
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("id", note.getId());
            row.put("body", note.getBody());
            row.put("at", note.getCreatedAt());
            return row;
        }).toList());
        return body;
    }

    @Transactional
    public Map<String, Object> addNote(User admin, Long id, String body) {
        requireAdmin(admin);
        if (body == null || body.isBlank()) {
            throw new CodedException(422, "NOTE_REQUIRED", "Write a note");
        }
        bookings.findById(id).orElseThrow(() -> new ResourceNotFoundException("Booking", id));
        BookingAdminNote note = notes.save(BookingAdminNote.builder().bookingId(id).authorUserId(admin.getId()).body(body.trim()).build());
        return Map.of("id", note.getId());
    }

    @Transactional
    public Map<String, Object> spam(User admin, Long id) {
        requireAdmin(admin);
        Booking booking = bookings.findById(id).orElseThrow(() -> new ResourceNotFoundException("Booking", id));
        booking.setSpamFlag(true);
        booking.setStatus(Booking.BookingStatus.CANCELLED);
        booking.setClosedReasonCode("SPAM");
        booking.setClosedAt(LocalDateTime.now());
        bookings.save(booking);
        audit(admin, "ENQUIRY_SPAM", "booking", id, null);
        return meta(booking);
    }

    @Transactional
    public Map<String, Object> override(User admin, Long id, String status, String reason) {
        requireAdmin(admin);
        if (reason == null || reason.trim().length() < 3) {
            throw new CodedException(422, "REASON_REQUIRED", "A reason is required");
        }
        Booking booking = bookings.findById(id).orElseThrow(() -> new ResourceNotFoundException("Booking", id));
        String from = booking.getStatus().name();
        booking.setStatus(Booking.BookingStatus.valueOf(status));
        bookings.save(booking);
        audit(admin, "ENQUIRY_OVERRIDE", "booking", id, "{\"from\":\"" + from + "\",\"to\":\"" + status + "\",\"reason\":\"" + reason.trim().replace("\"", "'") + "\"}");
        return meta(booking);
    }

    @Transactional(readOnly = true)
    public List<Map<String, Object>> reports() {
        List<Map<String, Object>> rows = new ArrayList<>();
        for (ConversationReport report : reports.findAll()) {
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("id", report.getId());
            row.put("type", report.getType().name());
            row.put("status", report.getStatus().name());
            row.put("conversationId", report.getConversationId());
            row.put("createdAt", report.getCreatedAt());
            row.put("excerpts", excerpts.findByReportIdOrderByIdAsc(report.getId()).size());
            rows.add(row);
        }
        return rows;
    }

    @Transactional(readOnly = true)
    public Map<String, Object> report(Long id) {
        ConversationReport report = reports.findById(id).orElseThrow(() -> new ResourceNotFoundException("Report", id));
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("id", report.getId());
        body.put("type", report.getType().name());
        body.put("status", report.getStatus().name());
        body.put("description", report.getDescription());
        body.put("excerpts", excerpts.findByReportIdOrderByIdAsc(id).stream().map(excerpt -> {
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("messageId", excerpt.getMessageId());
            row.put("body", excerpt.getBodySnapshot());
            return row;
        }).toList());
        return body;
    }

    @Transactional
    public List<Map<String, Object>> loadThread(User admin, Long reportId, String reason) {
        requireAdmin(admin);
        if (reason == null || reason.trim().length() < 10) {
            throw new CodedException(422, "REASON_REQUIRED", "Give a reason of at least 10 characters");
        }
        ConversationReport report = reports.findById(reportId).orElseThrow(() -> new ResourceNotFoundException("Report", reportId));
        audit(admin, "REPORT_THREAD_OPENED", "conversation_report", reportId, reason.trim());
        Conversation thread = conversations.findById(report.getConversationId()).orElse(null);
        if (thread != null) {
            User traveller = users.findById(thread.getTravellerUserId()).orElse(admin);
            Message notice = Message.builder()
                    .sender(admin)
                    .receiver(traveller)
                    .message("")
                    .isRead(false)
                    .conversationId(thread.getId())
                    .kind(EnquiryVocabulary.MessageKind.SYSTEM)
                    .systemEventType("MODERATION_NOTICE")
                    .payloadJson("{\"notice\":\"An administrator opened this conversation to review a report.\"}")
                    .build();
            messages.save(notice);
        }
        List<Map<String, Object>> rows = new ArrayList<>();
        if (thread != null) {
            for (Message message : messages.findByConversationIdOrderByIdAsc(thread.getId())) {
                Map<String, Object> row = new LinkedHashMap<>();
                row.put("id", message.getId());
                row.put("senderId", message.getSender() == null ? null : message.getSender().getId());
                row.put("body", message.getDeletedAt() == null ? message.getMessage() : "");
                row.put("kind", message.getKind() == null ? "USER" : message.getKind().name());
                row.put("systemEventType", message.getSystemEventType());
                row.put("createdAt", message.getCreatedAt());
                rows.add(row);
            }
        }
        return rows;
    }

    public String setting(String key) {
        return platform.setting(key, "");
    }

    public void putSetting(User admin, String key, String value) {
        platform.putSetting(admin, key, value);
    }

    private Map<String, Object> meta(Booking booking) {
        Map<String, Object> row = new LinkedHashMap<>();
        row.put("id", booking.getId());
        row.put("reference", booking.getReference());
        row.put("status", booking.getStatus().name());
        row.put("arrangedState", booking.getArrangedState() == null ? "NONE" : booking.getArrangedState().name());
        row.put("threadId", booking.getThreadId());
        row.put("bookingDate", booking.getBookingDate());
        row.put("spam", Boolean.TRUE.equals(booking.getSpamFlag()));
        if (booking.getTour() != null) {
            row.put("tourTitle", booking.getTour().getTitle());
        }
        if (booking.getTourist() != null) {
            row.put("travellerName", booking.getTourist().getFirstName());
        }
        return row;
    }

    private void requireAdmin(User user) {
        if (user.getRole() != User.UserRole.ADMIN) {
            throw new CodedException(403, "FORBIDDEN", "Admins only");
        }
    }

    private void audit(User admin, String action, String type, Long id, String after) {
        audits.save(AuditEvent.builder()
                .actorUserId(admin.getId())
                .actorRole("ADMIN")
                .action(action)
                .subjectType(type)
                .subjectId(id)
                .afterJson(after)
                .build());
    }
}
