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

import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

import static com.seaandtea.entity.EnquiryVocabulary.ArrangedState;
import static com.seaandtea.entity.EnquiryVocabulary.BookingOrigin;
import static com.seaandtea.entity.EnquiryVocabulary.MessageKind;
import static com.seaandtea.entity.EnquiryVocabulary.ProviderType;
import static com.seaandtea.entity.EnquiryVocabulary.ReportStatus;
import static com.seaandtea.entity.EnquiryVocabulary.ReportType;
import static com.seaandtea.entity.EnquiryVocabulary.SourceChannel;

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
    private final AgencyRepository agencies;
    private final GuideRepository guides;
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
        List<ConversationReport> all = new ArrayList<>(reports.findAll());
        all.sort(Comparator.comparing(ConversationReport::getCreatedAt, Comparator.nullsLast(Comparator.reverseOrder()))
                .thenComparing(ConversationReport::getId, Comparator.nullsLast(Comparator.reverseOrder())));
        List<Map<String, Object>> rows = new ArrayList<>();
        for (ConversationReport report : all) {
            rows.add(reportSummary(report));
        }
        return rows;
    }

    @Transactional(readOnly = true)
    public Map<String, Object> report(Long id) {
        ConversationReport report = reports.findById(id).orElseThrow(() -> new ResourceNotFoundException("Report", id));
        Map<String, Object> body = reportSummary(report);
        body.put("excerpts", excerpts.findByReportIdOrderByIdAsc(id).stream().map(excerpt -> {
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("messageId", excerpt.getMessageId());
            row.put("body", excerpt.getBodySnapshot());
            return row;
        }).toList());
        return body;
    }

    private Map<String, Object> reportSummary(ConversationReport report) {
        Map<String, Object> row = new LinkedHashMap<>();
        row.put("id", report.getId());
        row.put("type", report.getType() == null ? "OTHER" : report.getType().name());
        row.put("status", report.getStatus() == null ? ReportStatus.OPEN.name() : report.getStatus().name());
        row.put("conversationId", report.getConversationId());
        row.put("bookingId", report.getBookingId());
        row.put("description", report.getDescription());
        row.put("reporterName", report.getReportedBy() == null ? null : personName(users.findById(report.getReportedBy()).orElse(null)));
        row.put("createdAt", report.getCreatedAt());
        row.put("updatedAt", report.getUpdatedAt());
        row.put("resolutionNote", report.getResolutionNote());
        row.put("excerpts", excerpts.findByReportIdOrderByIdAsc(report.getId()).size());
        return row;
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

    @Transactional(readOnly = true)
    public Map<String, Object> desk() {
        LocalDateTime now = LocalDateTime.now();
        LocalDateTime startToday = LocalDate.now().atStartOfDay();
        LocalDateTime startYesterday = startToday.minusDays(1);
        Set<Long> resolvedBookings = resolvedBookingIds();
        List<Map<String, Object>> cases = new ArrayList<>();
        int openEnquiries = 0;
        int slaBreaches = 0;
        int activeDisputes = 0;
        int highPriority = 0;
        List<Long> todayResponses = new ArrayList<>();
        List<Long> yesterdayResponses = new ArrayList<>();

        for (Booking booking : bookings.findAll()) {
            if (!isDeskEnquiry(booking)) continue;
            boolean resolved = isBookingResolved(booking, resolvedBookings);
            Map<String, Object> row = bookingCase(booking, resolved, now);
            cases.add(row);
            if (booking.getFirstReplyAt() != null) {
                Long minutes = minutesBetween(openedAt(booking), booking.getFirstReplyAt());
                if (minutes != null && !booking.getFirstReplyAt().isBefore(startToday)) todayResponses.add(minutes);
                else if (minutes != null && !booking.getFirstReplyAt().isBefore(startYesterday)) yesterdayResponses.add(minutes);
            }
            if (resolved) continue;
            openEnquiries += 1;
            if (Boolean.TRUE.equals(row.get("slaBreach"))) slaBreaches += 1;
            if ("DISPUTE".equals(row.get("category"))) {
                activeDisputes += 1;
                if ("HIGH".equals(row.get("priority"))) highPriority += 1;
            }
        }
        for (ConversationReport report : reports.findAll()) {
            boolean resolved = report.getStatus() == ReportStatus.RESOLVED;
            Conversation thread = conversations.findById(report.getConversationId()).orElse(null);
            Map<String, Object> row = reportCase(report, thread, resolved);
            cases.add(row);
            if (resolved) continue;
            activeDisputes += 1;
            if ("HIGH".equals(row.get("priority"))) highPriority += 1;
        }
        cases.sort(Comparator.comparing((Map<String, Object> row) -> String.valueOf(row.get("activityAt"))).reversed());

        int revealsToday = 0;
        for (AuditEvent event : audits.findByActionAndCreatedAtAfter("CONTACT_REVEAL", startToday.minusSeconds(1))) {
            if (event.getCreatedAt() != null && !event.getCreatedAt().isBefore(startToday)) revealsToday += 1;
        }
        Integer avgToday = average(todayResponses);
        Integer avgYesterday = average(yesterdayResponses);
        Map<String, Object> kpis = new LinkedHashMap<>();
        kpis.put("openEnquiries", openEnquiries);
        kpis.put("slaBreaches", slaBreaches);
        kpis.put("activeDisputes", activeDisputes);
        kpis.put("highPriority", highPriority);
        kpis.put("contactRevealsToday", revealsToday);
        kpis.put("avgFirstResponseMinutes", avgToday);
        kpis.put("avgFirstResponseDeltaMinutes", avgToday == null || avgYesterday == null ? null : avgToday - avgYesterday);
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("kpis", kpis);
        body.put("cases", cases);
        return body;
    }

    @Transactional(readOnly = true)
    public Map<String, Object> deskCase(String kind, Long id) {
        boolean report = reportKind(kind);
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("item", report ? requireReportCase(id) : requireBookingCase(id));
        body.put("timeline", report ? reportTimeline(id) : bookingTimeline(id));
        body.put("reveal", lastReveal(report ? "conversation_report" : "booking", id));
        return body;
    }

    @Transactional
    public Map<String, Object> reveal(User admin, String kind, Long id, String reason) {
        requireAdmin(admin);
        String justification = requireReason(reason);
        boolean report = reportKind(kind);
        if (report) {
            reports.findById(id).orElseThrow(() -> new ResourceNotFoundException("Report", id));
        } else {
            bookings.findById(id).orElseThrow(() -> new ResourceNotFoundException("Booking", id));
        }
        String subject = report ? "conversation_report" : "booking";
        audit(admin, "CONTACT_REVEAL", subject, id, justification);
        Map<String, Object> contacts = report ? reportContacts(id) : bookingContacts(id);
        contacts.put("adminId", admin.getId());
        contacts.put("at", iso(LocalDateTime.now()));
        return contacts;
    }

    @Transactional
    public Map<String, Object> reply(User admin, String kind, Long id, String text, String mode) {
        requireAdmin(admin);
        String body = text == null ? "" : text.trim();
        if (body.isEmpty()) throw new CodedException(422, "NOTE_REQUIRED", "Write a message");
        if (body.length() > 2000) throw new CodedException(422, "NOTE_TOO_LONG", "Keep the message under 2000 characters");
        boolean internal = "INTERNAL".equalsIgnoreCase(mode);
        if (reportKind(kind)) {
            ConversationReport report = reports.findById(id).orElseThrow(() -> new ResourceNotFoundException("Report", id));
            if (internal) {
                audit(admin, "ADMIN_NOTE", "conversation_report", id, body);
            } else {
                Conversation thread = conversations.findById(report.getConversationId()).orElse(null);
                deliver(admin, thread, null, body);
            }
        } else {
            Booking booking = bookings.findById(id).orElseThrow(() -> new ResourceNotFoundException("Booking", id));
            if (internal) {
                notes.save(BookingAdminNote.builder().bookingId(id).authorUserId(admin.getId()).body(body).build());
            } else {
                Conversation thread = threadFor(booking);
                deliver(admin, thread, booking, body);
                EnquiryRules.staffReply(booking);
                if (booking.getFirstReplyBy() == null && booking.getFirstReplyAt() != null) {
                    booking.setFirstReplyBy(admin.getId());
                }
                booking.setLastActivityAt(LocalDateTime.now());
                bookings.save(booking);
            }
        }
        return Map.of("ok", true);
    }

    @Transactional
    public Map<String, Object> escalate(User admin, String kind, Long id) {
        requireAdmin(admin);
        if (reportKind(kind)) {
            ConversationReport report = reports.findById(id).orElseThrow(() -> new ResourceNotFoundException("Report", id));
            if (report.getStatus() == ReportStatus.RESOLVED) {
                throw new CodedException(422, "CASE_CLOSED", "This report is already resolved");
            }
            report.setStatus(ReportStatus.IN_REVIEW);
            report.setUpdatedAt(LocalDateTime.now());
            reports.save(report);
            audit(admin, "ENQUIRY_ESCALATED", "conversation_report", id, null);
            Conversation thread = conversations.findById(report.getConversationId()).orElse(null);
            systemNotice(thread, admin, "CASE_ESCALATED", "An administrator escalated this report for review.");
        } else {
            Booking booking = bookings.findById(id).orElseThrow(() -> new ResourceNotFoundException("Booking", id));
            if (terminal(booking)) throw new CodedException(422, "CASE_CLOSED", "This enquiry is already closed");
            booking.setArrangedState(ArrangedState.DISPUTED);
            booking.setLastActivityAt(LocalDateTime.now());
            bookings.save(booking);
            audit(admin, "ENQUIRY_ESCALATED", "booking", id, null);
            systemNotice(threadFor(booking), admin, "CASE_ESCALATED", "An administrator escalated this enquiry for review.");
        }
        return Map.of("ok", true);
    }

    @Transactional
    public Map<String, Object> resolve(User admin, String kind, Long id, String note) {
        requireAdmin(admin);
        String resolution = note == null ? "" : note.trim();
        if (reportKind(kind)) {
            ConversationReport report = reports.findById(id).orElseThrow(() -> new ResourceNotFoundException("Report", id));
            report.setStatus(ReportStatus.RESOLVED);
            report.setResolvedBy(admin.getId());
            if (!resolution.isEmpty()) report.setResolutionNote(resolution.length() > 1000 ? resolution.substring(0, 1000) : resolution);
            report.setUpdatedAt(LocalDateTime.now());
            reports.save(report);
            audit(admin, "ENQUIRY_RESOLVED", "conversation_report", id, resolution.isEmpty() ? null : resolution);
            systemNotice(conversations.findById(report.getConversationId()).orElse(null), admin, "CASE_RESOLVED", "An administrator marked this report resolved.");
        } else {
            Booking booking = bookings.findById(id).orElseThrow(() -> new ResourceNotFoundException("Booking", id));
            audit(admin, "ENQUIRY_RESOLVED", "booking", id, resolution.isEmpty() ? null : resolution);
            if (!resolution.isEmpty()) {
                notes.save(BookingAdminNote.builder().bookingId(id).authorUserId(admin.getId()).body(resolution).build());
            }
            systemNotice(threadFor(booking), admin, "CASE_RESOLVED", "An administrator marked this enquiry resolved.");
        }
        return Map.of("ok", true);
    }

    private Map<String, Object> requireBookingCase(Long id) {
        Booking booking = bookings.findById(id).orElseThrow(() -> new ResourceNotFoundException("Booking", id));
        return bookingCase(booking, isBookingResolved(booking, resolvedBookingIds()), LocalDateTime.now());
    }

    private Map<String, Object> requireReportCase(Long id) {
        ConversationReport report = reports.findById(id).orElseThrow(() -> new ResourceNotFoundException("Report", id));
        return reportCase(report, conversations.findById(report.getConversationId()).orElse(null), report.getStatus() == ReportStatus.RESOLVED);
    }

    private Map<String, Object> bookingCase(Booking booking, boolean resolved, LocalDateTime now) {
        String category = categoryOf(booking);
        LocalDateTime opened = openedAt(booking);
        boolean sla = !resolved && booking.getFirstReplyAt() == null && opened != null && opened.isBefore(now.minusHours(2));
        String priority = "DISPUTE".equals(category) || sla ? "HIGH" : "NORMAL";
        String workflow = resolved ? "RESOLVED" : ("DISPUTE".equals(category) || sla ? "AWAITING_ADMIN" : "OPEN");
        User traveller = booking.getTourist();
        Guide guide = booking.getGuide();
        String travelerName = travelerName(booking, traveller);
        String operatorName = guideName(guide);
        String place = booking.getTour() == null ? null : blankToNull(booking.getTour().getDestination());
        String summary = blankToNull(booking.getSpecialRequests());
        if (summary == null && Boolean.TRUE.equals(booking.getSpamFlag())) summary = "Marked as spam.";
        if (summary == null && booking.getClosedNote() != null) summary = booking.getClosedNote();
        Map<String, Object> row = baseCase("enquiry", booking.getId(), referenceOf(booking), category, workflow, priority, resolved, sla);
        row.put("title", booking.getTour() == null ? "Enquiry" : booking.getTour().getTitle());
        row.put("travelerName", travelerName);
        row.put("operatorRole", "Guide");
        row.put("operatorName", operatorName);
        row.put("place", place);
        row.put("parties", parties(travelerName, "Guide", operatorName));
        row.put("summary", clip(summary));
        row.put("tourDate", booking.getBookingDate() == null ? null : booking.getBookingDate().toString());
        row.put("activityAt", iso(booking.getLastActivityAt() != null ? booking.getLastActivityAt() : opened));
        return row;
    }

    private Map<String, Object> reportCase(ConversationReport report, Conversation thread, boolean resolved) {
        ReportType type = report.getType();
        boolean severe = type == ReportType.HARASSMENT || type == ReportType.SCAM_OR_PAYMENT_CONCERN;
        String priority = severe ? "HIGH" : "MEDIUM";
        User traveller = thread == null ? null : users.findById(thread.getTravellerUserId()).orElse(null);
        Guide guide = guideFor(thread);
        Agency agency = agencyFor(thread);
        String travelerName = personName(traveller);
        String operatorRole = agency != null && guide == null ? "Agency" : "Guide";
        String operatorName = agency != null && guide == null ? agency.getName() : guideName(guide);
        if (operatorName == null && agency != null) operatorName = agency.getName();
        String summary = blankToNull(report.getDescription());
        Map<String, Object> row = baseCase("report", report.getId(), "ST-" + report.getId(), "AGENCY_REPORT", resolved ? "RESOLVED" : "UNDER_REVIEW", priority, resolved, false);
        row.put("title", reportTitle(report, thread));
        row.put("travelerName", travelerName);
        row.put("operatorRole", operatorRole);
        row.put("operatorName", operatorName);
        row.put("place", agency == null ? null : blankToNull(agency.getCity()));
        row.put("parties", agency != null && travelerName == null ? "Agency: " + agency.getName() : parties(travelerName, operatorRole, operatorName));
        row.put("summary", clip(summary));
        row.put("tourDate", null);
        row.put("activityAt", iso(report.getUpdatedAt() != null ? report.getUpdatedAt() : report.getCreatedAt()));
        return row;
    }

    private Map<String, Object> baseCase(String kind, Long id, String reference, String category, String workflow, String priority, boolean resolved, boolean sla) {
        Map<String, Object> row = new LinkedHashMap<>();
        row.put("key", kind + "-" + id);
        row.put("kind", kind);
        row.put("id", id);
        row.put("reference", reference);
        row.put("category", category);
        row.put("workflow", workflow);
        row.put("priority", priority);
        row.put("resolved", resolved);
        row.put("slaBreach", sla);
        return row;
    }

    private List<Map<String, Object>> bookingTimeline(Long id) {
        Booking booking = bookings.findById(id).orElseThrow(() -> new ResourceNotFoundException("Booking", id));
        List<Map<String, Object>> rows = new ArrayList<>();
        Conversation thread = threadFor(booking);
        List<Message> threadMessages = thread == null ? List.of() : messages.findByConversationIdOrderByIdAsc(thread.getId());
        String request = blankToNull(booking.getSpecialRequests());
        boolean echoed = request != null && threadMessages.stream().anyMatch(message -> request.equals(message.getMessage()));
        if (request != null && !echoed) {
            rows.add(timeline("request-" + id, "TRAVELER", travelerName(booking, booking.getTourist()), request, openedAt(booking)));
        }
        for (Message message : threadMessages) rows.add(messageRow(message, thread));
        for (BookingEvent event : events.findByBookingIdOrderByCreatedAtAsc(id)) {
            rows.add(timeline("event-" + event.getId(), "SYSTEM", "System Alert", eventBody(event), event.getCreatedAt()));
        }
        for (BookingAdminNote note : notes.findByBookingIdOrderByCreatedAtAsc(id)) {
            rows.add(timeline("note-" + note.getId(), "INTERNAL", "Internal note", note.getBody(), note.getCreatedAt()));
        }
        rows.sort(Comparator.comparing((Map<String, Object> row) -> String.valueOf(row.get("at"))));
        return rows;
    }

    private List<Map<String, Object>> reportTimeline(Long id) {
        ConversationReport report = reports.findById(id).orElseThrow(() -> new ResourceNotFoundException("Report", id));
        Conversation thread = conversations.findById(report.getConversationId()).orElse(null);
        List<Map<String, Object>> rows = new ArrayList<>();
        List<Message> threadMessages = thread == null ? List.of() : messages.findByConversationIdOrderByIdAsc(thread.getId());
        String description = blankToNull(report.getDescription());
        if (description != null && threadMessages.stream().noneMatch(message -> description.equals(message.getMessage()))) {
            User reporter = report.getReportedBy() == null ? null : users.findById(report.getReportedBy()).orElse(null);
            String role = thread != null && reporter != null && reporter.getId().equals(thread.getTravellerUserId()) ? "TRAVELER" : "GUIDE";
            rows.add(timeline("report-" + id, role, personName(reporter) == null ? "Report" : personName(reporter), description, report.getCreatedAt()));
        }
        for (Message message : threadMessages) rows.add(messageRow(message, thread));
        if (threadMessages.isEmpty()) {
            for (ReportExcerpt excerpt : excerpts.findByReportIdOrderByIdAsc(id)) {
                if (excerpt.getBodySnapshot() == null || excerpt.getBodySnapshot().isBlank()) continue;
                rows.add(timeline("excerpt-" + excerpt.getId(), "GUIDE", "Reported message", excerpt.getBodySnapshot(), report.getCreatedAt()));
            }
        }
        for (AuditEvent event : audits.findBySubjectTypeAndSubjectIdAndActionOrderByCreatedAtDesc("conversation_report", id, "ADMIN_NOTE")) {
            rows.add(timeline("audit-" + event.getId(), "INTERNAL", "Internal note", event.getAfterJson(), event.getCreatedAt()));
        }
        rows.sort(Comparator.comparing((Map<String, Object> row) -> String.valueOf(row.get("at"))));
        return rows;
    }

    private Map<String, Object> messageRow(Message message, Conversation thread) {
        boolean system = message.getKind() == MessageKind.SYSTEM || (message.getSystemEventType() != null && (message.getMessage() == null || message.getMessage().isBlank()));
        User sender = message.getSender();
        String role = "GUIDE";
        String author = personName(sender);
        if (system) {
            role = "SYSTEM";
            author = "System Alert";
        } else if (sender != null && sender.getRole() == User.UserRole.ADMIN) {
            role = "ADMIN";
            author = "Admin";
        } else if (thread != null && sender != null && sender.getId().equals(thread.getTravellerUserId())) {
            role = "TRAVELER";
        }
        String body = message.getDeletedAt() != null ? "" : blankToNull(message.getMessage());
        if (body == null) body = notice(message.getPayloadJson());
        if (body == null) body = humanize(message.getSystemEventType());
        return timeline("message-" + message.getId(), role, author == null ? "Message" : author, body, message.getCreatedAt());
    }

    private Map<String, Object> timeline(String id, String role, String author, String body, LocalDateTime at) {
        Map<String, Object> row = new LinkedHashMap<>();
        row.put("id", id);
        row.put("role", role);
        row.put("author", author);
        row.put("body", body == null ? "" : body);
        row.put("at", iso(at));
        return row;
    }

    private Map<String, Object> lastReveal(String subject, Long id) {
        List<AuditEvent> rows = audits.findBySubjectTypeAndSubjectIdAndActionOrderByCreatedAtDesc(subject, id, "CONTACT_REVEAL");
        Map<String, Object> reveal = new LinkedHashMap<>();
        if (rows.isEmpty()) {
            reveal.put("adminId", null);
            reveal.put("at", null);
            return reveal;
        }
        AuditEvent latest = rows.get(0);
        reveal.put("adminId", latest.getActorUserId());
        reveal.put("at", iso(latest.getCreatedAt()));
        return reveal;
    }

    private Map<String, Object> bookingContacts(Long id) {
        Booking booking = bookings.findById(id).orElseThrow(() -> new ResourceNotFoundException("Booking", id));
        User traveller = booking.getTourist();
        Guide guide = booking.getGuide();
        Map<String, Object> row = new LinkedHashMap<>();
        row.put("travelerPhone", traveller == null ? null : blankToNull(traveller.getPhone()));
        row.put("travelerEmail", traveller == null ? null : blankToNull(traveller.getEmail()));
        row.put("operatorRole", "Guide");
        row.put("operatorPhone", guide == null ? null : blankToNull(guide.getPublicPhone()));
        row.put("operatorEmail", guide == null ? null : blankToNull(guide.getPublicEmail()));
        return row;
    }

    private Map<String, Object> reportContacts(Long id) {
        ConversationReport report = reports.findById(id).orElseThrow(() -> new ResourceNotFoundException("Report", id));
        Conversation thread = conversations.findById(report.getConversationId()).orElse(null);
        User traveller = thread == null ? null : users.findById(thread.getTravellerUserId()).orElse(null);
        Guide guide = guideFor(thread);
        Agency agency = agencyFor(thread);
        boolean agencyOperator = agency != null && guide == null;
        Map<String, Object> row = new LinkedHashMap<>();
        row.put("travelerPhone", traveller == null ? null : blankToNull(traveller.getPhone()));
        row.put("travelerEmail", traveller == null ? null : blankToNull(traveller.getEmail()));
        row.put("operatorRole", agencyOperator ? "Agency" : "Guide");
        row.put("operatorPhone", agencyOperator ? blankToNull(agency.getPublicPhone()) : (guide == null ? null : blankToNull(guide.getPublicPhone())));
        row.put("operatorEmail", agencyOperator ? blankToNull(agency.getPublicEmail()) : (guide == null ? null : blankToNull(guide.getPublicEmail())));
        return row;
    }

    private void deliver(User admin, Conversation thread, Booking booking, String text) {
        if (thread == null) throw new CodedException(422, "NO_THREAD", "This case has no thread yet. Save an internal note instead.");
        User traveller = users.findById(thread.getTravellerUserId()).orElse(admin);
        Message message = messages.save(Message.builder()
                .sender(admin)
                .receiver(traveller)
                .message(text)
                .isRead(false)
                .conversationId(thread.getId())
                .kind(MessageKind.USER)
                .booking(booking)
                .build());
        touch(thread, message);
    }

    private void systemNotice(Conversation thread, User admin, String event, String notice) {
        if (thread == null || admin == null) return;
        User traveller = users.findById(thread.getTravellerUserId()).orElse(admin);
        Message message = messages.save(Message.builder()
                .sender(admin)
                .receiver(traveller)
                .message(notice)
                .isRead(false)
                .conversationId(thread.getId())
                .kind(MessageKind.SYSTEM)
                .systemEventType(event)
                .build());
        touch(thread, message);
    }

    private void touch(Conversation thread, Message message) {
        thread.setLastMessageId(message.getId());
        LocalDateTime at = message.getCreatedAt() == null ? LocalDateTime.now() : message.getCreatedAt();
        thread.setLastMessageAt(at);
        thread.setLastActivityAt(at);
        conversations.save(thread);
    }

    private Conversation threadFor(Booking booking) {
        if (booking.getThreadId() != null) {
            Conversation byId = conversations.findById(booking.getThreadId()).orElse(null);
            if (byId != null) return byId;
        }
        return conversations.findByBookingId(booking.getId()).orElse(null);
    }

    private boolean reportKind(String kind) {
        if ("report".equalsIgnoreCase(kind)) return true;
        if ("enquiry".equalsIgnoreCase(kind)) return false;
        throw new CodedException(404, "NOT_FOUND", "Case not found");
    }

    private boolean isDeskEnquiry(Booking booking) {
        if (booking.getThreadId() != null || Boolean.TRUE.equals(booking.getSpamFlag())) return true;
        if (booking.getArrangedState() == ArrangedState.DISPUTED) return true;
        if (booking.getOrigin() == BookingOrigin.SITE) return true;
        SourceChannel channel = booking.getSourceChannel();
        return channel == SourceChannel.FORM || channel == SourceChannel.GENERAL_CHAT;
    }

    private boolean isBookingResolved(Booking booking, Set<Long> resolvedIds) {
        if (terminal(booking) || Boolean.TRUE.equals(booking.getSpamFlag())) return true;
        return resolvedIds.contains(booking.getId());
    }

    private boolean terminal(Booking booking) {
        Booking.BookingStatus status = booking.getStatus();
        return status == Booking.BookingStatus.CANCELLED
                || status == Booking.BookingStatus.DECLINED
                || status == Booking.BookingStatus.COMPLETED;
    }

    private Set<Long> resolvedBookingIds() {
        Map<Long, LocalDateTime> resolvedAt = new HashMap<>();
        Map<Long, LocalDateTime> escalatedAt = new HashMap<>();
        for (AuditEvent event : audits.findByAction("ENQUIRY_RESOLVED")) {
            if ("booking".equals(event.getSubjectType()) && event.getSubjectId() != null) {
                resolvedAt.merge(event.getSubjectId(), event.getCreatedAt(), this::later);
            }
        }
        for (AuditEvent event : audits.findByAction("ENQUIRY_ESCALATED")) {
            if ("booking".equals(event.getSubjectType()) && event.getSubjectId() != null) {
                escalatedAt.merge(event.getSubjectId(), event.getCreatedAt(), this::later);
            }
        }
        Set<Long> ids = new HashSet<>();
        for (Map.Entry<Long, LocalDateTime> entry : resolvedAt.entrySet()) {
            LocalDateTime escalated = escalatedAt.get(entry.getKey());
            if (escalated == null || entry.getValue() == null || !escalated.isAfter(entry.getValue())) ids.add(entry.getKey());
        }
        return ids;
    }

    private LocalDateTime later(LocalDateTime left, LocalDateTime right) {
        if (left == null) return right;
        if (right == null) return left;
        return left.isAfter(right) ? left : right;
    }

    private String categoryOf(Booking booking) {
        if (booking.getArrangedState() == ArrangedState.DISPUTED) return "DISPUTE";
        if (booking.getPaymentStatus() == Booking.PaymentStatus.REFUNDED || paymentLanguage(booking.getSpecialRequests()) || paymentLanguage(booking.getClosedNote())) {
            return "BOOKING_ISSUE";
        }
        return "CUSTOM_TOUR";
    }

    private boolean paymentLanguage(String text) {
        if (text == null) return false;
        String normalized = text.toLowerCase(Locale.ROOT);
        return normalized.contains("payment") || normalized.contains("refund") || normalized.contains("checkout") || normalized.contains("charged");
    }

    private String referenceOf(Booking booking) {
        String reference = booking.getReference();
        if (reference == null || reference.isBlank()) return "ST-" + booking.getId();
        return reference.startsWith("ST-") ? reference : "ST-" + reference;
    }

    private LocalDateTime openedAt(Booking booking) {
        if (booking.getRequestedAt() != null) return booking.getRequestedAt();
        return booking.getCreatedAt();
    }

    private String reportTitle(ConversationReport report, Conversation thread) {
        if (thread != null && thread.getBookingId() != null) {
            Booking booking = bookings.findById(thread.getBookingId()).orElse(null);
            if (booking != null && booking.getTour() != null && booking.getTour().getTitle() != null) return booking.getTour().getTitle();
        }
        return humanize(report.getType() == null ? "Report" : report.getType().name());
    }

    private Guide guideFor(Conversation thread) {
        if (thread == null) return null;
        if (thread.getProviderType() == ProviderType.GUIDE && thread.getProviderId() != null) {
            Guide guide = guides.findById(thread.getProviderId()).orElse(null);
            if (guide != null) return guide;
        }
        if (thread.getProviderUserId() != null) return guides.findByUserId(thread.getProviderUserId()).orElse(null);
        return null;
    }

    private Agency agencyFor(Conversation thread) {
        if (thread == null) return null;
        if (thread.getAgencyId() != null) return agencies.findById(thread.getAgencyId()).orElse(null);
        if (thread.getProviderType() == ProviderType.AGENCY && thread.getProviderId() != null) {
            return agencies.findById(thread.getProviderId()).orElse(null);
        }
        return null;
    }

    private String travelerName(Booking booking, User traveller) {
        if (booking.getLeadTravellerName() != null && !booking.getLeadTravellerName().isBlank()) return booking.getLeadTravellerName().trim();
        return personName(traveller);
    }

    private String guideName(Guide guide) {
        if (guide == null) return null;
        String name = personName(guide.getUser());
        if (name != null) return name;
        return blankToNull(guide.getCompanyName());
    }

    private String personName(User user) {
        if (user == null) return null;
        String name = ((user.getFirstName() == null ? "" : user.getFirstName()) + " " + (user.getLastName() == null ? "" : user.getLastName())).trim();
        return name.isEmpty() ? null : name;
    }

    private String parties(String travelerName, String operatorRole, String operatorName) {
        List<String> parts = new ArrayList<>();
        if (travelerName != null) parts.add("Traveler: " + travelerName);
        if (operatorName != null) parts.add(operatorRole + ": " + operatorName);
        return String.join(" · ", parts);
    }

    private String eventBody(BookingEvent event) {
        if (event.getFromStatus() != null && event.getToStatus() != null) {
            return "Status changed from " + humanize(event.getFromStatus()) + " to " + humanize(event.getToStatus());
        }
        return humanize(event.getType());
    }

    private String humanize(String value) {
        if (value == null || value.isBlank()) return "Update";
        String[] words = value.toLowerCase(Locale.ROOT).split("_");
        StringBuilder builder = new StringBuilder();
        for (String word : words) {
            if (word.isBlank()) continue;
            if (builder.length() > 0) builder.append(' ');
            builder.append(Character.toUpperCase(word.charAt(0))).append(word.substring(1));
        }
        return builder.toString();
    }

    private String notice(String payload) {
        if (payload == null) return null;
        int key = payload.indexOf("\"notice\"");
        if (key < 0) return null;
        int start = payload.indexOf('"', payload.indexOf(':', key) + 1);
        int end = start < 0 ? -1 : payload.indexOf('"', start + 1);
        if (start < 0 || end < 0) return null;
        String value = payload.substring(start + 1, end).trim();
        return value.isEmpty() ? null : value;
    }

    private String requireReason(String reason) {
        String value = reason == null ? "" : reason.trim();
        if (value.length() < 10) throw new CodedException(422, "REASON_REQUIRED", "Give a reason of at least 10 characters");
        return value.length() > 1000 ? value.substring(0, 1000) : value;
    }

    private Long minutesBetween(LocalDateTime start, LocalDateTime end) {
        if (start == null || end == null || end.isBefore(start)) return null;
        return Duration.between(start, end).toMinutes();
    }

    private Integer average(List<Long> values) {
        if (values.isEmpty()) return null;
        long total = 0;
        for (Long value : values) total += value;
        return (int) Math.round(total / (double) values.size());
    }

    private String clip(String value) {
        if (value == null) return null;
        String trimmed = value.trim();
        if (trimmed.length() <= 180) return trimmed;
        return trimmed.substring(0, 177) + "...";
    }

    private String blankToNull(String value) {
        if (value == null || value.isBlank()) return null;
        return value.trim();
    }

    private String iso(LocalDateTime value) {
        return value == null ? null : value.toString();
    }
}
