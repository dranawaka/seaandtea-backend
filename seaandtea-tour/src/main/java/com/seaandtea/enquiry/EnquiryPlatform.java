package com.seaandtea.enquiry;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.seaandtea.dto.BookingCreateRequest;
import com.seaandtea.dto.BookingResponse;
import com.seaandtea.entity.*;
import com.seaandtea.entity.AgencyVocabulary.AgencyStatus;
import com.seaandtea.entity.EnquiryVocabulary.*;
import com.seaandtea.exception.CodedException;
import com.seaandtea.exception.ResourceNotFoundException;
import com.seaandtea.repository.*;
import com.seaandtea.service.BookingService;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.temporal.ChronoUnit;
import java.util.*;

@Service
@RequiredArgsConstructor
public class EnquiryPlatform implements EnquiryBridge {

    private static final String SHORT_DISCLAIMER =
            "Prices and payment are arranged directly with the guide or agency. Sea & Tea is not a party to the payment.";

    private final ConversationRepository conversations;
    private final ConversationParticipantRepository participants;
    private final MessageRepository messages;
    private final BookingRepository bookings;
    private final UserRepository users;
    private final TourRepository tours;
    private final GuideRepository guides;
    private final AgencyRepository agencies;
    private final AgencyMemberRepository members;
    private final ChatBlockRepository blocks;
    private final ConversationReportRepository reports;
    private final ReportExcerptRepository excerpts;
    private final UserChatCounterRepository counters;
    private final BookingEventRepository events;
    private final BookingAdminNoteRepository notes;
    private final NotificationOutboxRepository outbox;
    private final NotificationPreferenceRepository preferences;
    private final ReminderLogRepository reminders;
    private final AppSettingRepository settings;
    private final ChatRateBucketRepository rates;
    private final AuditEventRepository audits;
    private final BookingService bookingService;
    private ObjectMapper json = new ObjectMapper();
    private NoopMailSender mail = new NoopMailSender();

    @Value("${enquiries.enabled:true}")
    private boolean enquiriesEnabled;

    @Value("${ledger.enabled:false}")
    private boolean ledgerEnabled;

    public boolean enabled() {
        return enquiriesEnabled;
    }

    public boolean ledgerOn() {
        return ledgerEnabled;
    }

    @Transactional
    public EnquiryResult createEnquiry(BookingCreateRequest request, String email) {
        if (request.getWebsite() != null && !request.getWebsite().isBlank()) {
            throw new CodedException(422, "REJECTED", "Could not send the enquiry");
        }
        User traveller = requireUser(email);
        if (request.getDate() == null || request.getDate().isBefore(LocalDate.now())) {
            throw new CodedException(422, "PAST_DATE", "Choose today or a future date");
        }
        if (request.getDate().isAfter(LocalDate.now().plusDays(730))) {
            throw new CodedException(422, "DATE_TOO_FAR", "Choose a date within two years");
        }
        int adults = request.getAdults() == null ? (request.getNumberOfPeople() == null ? 0 : request.getNumberOfPeople()) : request.getAdults();
        int children = request.getChildren() == null ? 0 : request.getChildren();
        int party = adults + children;
        if (request.getNumberOfPeople() != null && request.getAdults() == null) {
            party = request.getNumberOfPeople();
            adults = party;
        }
        if (adults < 1 || party < 1 || party > 50) {
            throw new CodedException(422, "INVALID_PARTY", "At least one adult is required");
        }
        if ("FORM".equalsIgnoreCase(request.getSource())) {
            if (!Boolean.TRUE.equals(request.getAck())) {
                throw new CodedException(422, "ACK_REQUIRED", "Please confirm you understand how enquiries work");
            }
            if (request.getMessage() == null || request.getMessage().trim().length() < 10) {
                throw new CodedException(422, "MESSAGE_TOO_SHORT", "Tell the guide a little more (at least 10 characters)");
            }
        }
        if (request.getMessage() != null && request.getMessage().trim().length() > 1000) {
            throw new CodedException(422, "MESSAGE_TOO_LONG", "Keep the message under 1000 characters");
        }
        Tour tour = tours.findById(request.getTourId())
                .filter(item -> Boolean.TRUE.equals(item.getIsActive()))
                .orElseThrow(() -> new ResourceNotFoundException("Tour", request.getTourId()));
        if (tour.getAgency() != null && tour.getAgency().getStatus() != AgencyStatus.VERIFIED) {
            throw new CodedException(409, "AGENCY_NOT_BOOKABLE", "This operator is not taking new bookings");
        }
        if (tour.getGuide() != null && tour.getGuide().getUser() != null
                && traveller.getId().equals(tour.getGuide().getUser().getId())) {
            throw new CodedException(403, "OWN_TOUR", "You can't enquire about your own tour");
        }
        if (blocked(traveller, tour)) {
            throw new CodedException(403, "BLOCKED", "This guide can't take your enquiry right now.");
        }
        assertNotRestricted(traveller);
        hitRate(traveller.getId(), "enquiry-day", LocalDateTime.now().truncatedTo(ChronoUnit.DAYS), 10, 86400);
        hitRate(traveller.getId(), "enquiry-tour-" + tour.getId(), LocalDateTime.now().truncatedTo(ChronoUnit.DAYS), 3, 86400);
        if (!Boolean.TRUE.equals(traveller.getIsVerified())) {
            hitRate(traveller.getId(), "new-thread-day", LocalDateTime.now().truncatedTo(ChronoUnit.DAYS), 3, 86400);
        }

        List<Booking> open = bookings.findOpenForTouristTourDate(traveller.getId(), tour.getId(), request.getDate(),
                EnumSet.of(Booking.BookingStatus.PENDING, Booking.BookingStatus.REPLIED));
        if (!open.isEmpty()) {
            Booking existing = open.get(0);
            Conversation thread = conversations.findByBookingId(existing.getId()).orElse(null);
            if (request.getMessage() != null && !request.getMessage().isBlank() && thread != null) {
                storeUserMessage(thread, traveller, receiverFor(thread, traveller), request.getMessage().trim(), null, true, existing);
            }
            return new EnquiryResult(bookingService.present(existing), true);
        }

        BigDecimal price = tour.getPricePerPerson() == null ? BigDecimal.ZERO : tour.getPricePerPerson();
        BigDecimal total = price.multiply(BigDecimal.valueOf(party)).setScale(2, RoundingMode.HALF_UP);
        LocalTime start = tour.getDepartureTime() == null ? LocalTime.of(9, 0) : tour.getDepartureTime();
        int hours = tour.getDurationHours() == null ? 1 : Math.max(1, tour.getDurationHours());
        Booking booking = Booking.builder()
                .tour(tour)
                .tourist(traveller)
                .guide(tour.getGuide())
                .agency(tour.getAgency())
                .bookingDate(request.getDate())
                .startTime(start)
                .endTime(start.plusHours(Math.min(hours, 12)))
                .numberOfPeople(party)
                .totalAmount(total)
                .status(Booking.BookingStatus.PENDING)
                .paymentStatus(Booking.PaymentStatus.PENDING)
                .origin(BookingOrigin.SITE)
                .sourceChannel(SourceChannel.FORM)
                .adults(adults)
                .children(children)
                .childrenAges(request.getChildrenAges())
                .dateFlexible(request.getDateFlexible())
                .altDate(request.getAltDate())
                .pickupLocation(request.getPickupLocation())
                .languagePref(request.getLanguagePref())
                .leadTravellerName(request.getLeadTravellerName() == null ? traveller.getFirstName() : request.getLeadTravellerName())
                .disclaimerVersion(1)
                .requestedAt(LocalDateTime.now())
                .lastActivityAt(LocalDateTime.now())
                .arrangedState(ArrangedState.NONE)
                .paymentArrangement(PaymentArrangement.DIRECT)
                .specialRequests(trimToNull(request.getMessage()))
                .eventOccurrenceId(request.getEventOccurrenceId())
                .build();
        booking.setReference(uniqueReference());
        booking = bookings.save(booking);

        boolean agencyTour = tour.getAgency() != null && tour.getOwnerType() == com.seaandtea.entity.AgencyVocabulary.TourOwnerType.AGENCY;
        Long providerUserId = tour.getGuide() != null && tour.getGuide().getUser() != null ? tour.getGuide().getUser().getId() : null;
        Conversation thread = Conversation.builder()
                .type(ConversationType.ENQUIRY)
                .bookingId(booking.getId())
                .travellerUserId(traveller.getId())
                .providerType(agencyTour ? ProviderType.AGENCY : ProviderType.GUIDE)
                .providerId(agencyTour ? tour.getAgency().getId() : tour.getGuide().getId())
                .providerUserId(providerUserId)
                .agencyId(agencyTour ? tour.getAgency().getId() : null)
                .status(ConversationStatus.OPEN)
                .build();
        thread = conversations.save(thread);
        booking.setThreadId(thread.getId());
        bookings.save(booking);
        ensureParticipant(thread.getId(), traveller.getId(), ParticipantRole.TRAVELLER);
        String card = cardJson(booking, tour, request);
        storeSystem(thread, traveller, providerUser(thread), "ENQUIRY_CARD", card, MessageKind.ENQUIRY_CARD);
        if (request.getMessage() != null && !request.getMessage().isBlank()) {
            storeUserMessage(thread, traveller, providerUser(thread), request.getMessage().trim(), null, true, booking);
        }
        recordEvent(booking, "CREATED", traveller, null, "PENDING", "BOTH");
        enqueue(providerUserId, booking.getId(), thread.getId(), "N1", "N1:" + booking.getId(), false);
        enqueue(traveller.getId(), booking.getId(), thread.getId(), "N1t", "N1t:" + booking.getId(), false);
        return new EnquiryResult(bookingService.present(booking), false);
    }

    @Transactional
    public Map<String, Object> openGeneral(User user, String providerType, Long providerId) {
        ProviderType type = ProviderType.valueOf(providerType.toUpperCase(Locale.ROOT));
        Long providerUserId;
        Long agencyId = null;
        if (type == ProviderType.GUIDE) {
            Guide guide = guides.findById(providerId).orElseThrow(() -> new ResourceNotFoundException("Guide", providerId));
            if (guide.getUser() != null && guide.getUser().getId().equals(user.getId())) {
                throw new CodedException(403, "OWN_PROFILE", "You can't message yourself");
            }
            providerUserId = guide.getUser() == null ? null : guide.getUser().getId();
        } else {
            Agency agency = agencies.findById(providerId).orElseThrow(() -> new ResourceNotFoundException("Agency", providerId));
            agencyId = agency.getId();
            providerUserId = members.findByAgencyIdAndStatus(agency.getId(), com.seaandtea.entity.AgencyVocabulary.MemberStatus.ACTIVE).stream()
                    .filter(member -> member.getRole() == com.seaandtea.entity.AgencyVocabulary.AgencyRole.OWNER)
                    .map(member -> member.getUser().getId())
                    .findFirst().orElse(null);
            if (user.getId().equals(providerUserId)) {
                throw new CodedException(403, "OWN_PROFILE", "You can't message your own agency");
            }
        }
        if (isBlockedPair(user.getId(), providerUserId, agencyId)) {
            throw new CodedException(403, "BLOCKED", "This guide can't take your enquiry right now.");
        }
        Optional<Conversation> existing = conversations.findByTypeAndTravellerUserIdAndProviderTypeAndProviderId(
                ConversationType.GENERAL, user.getId(), type, providerId);
        if (existing.isPresent()) {
            return threadHeader(existing.get(), user);
        }
        Conversation created = conversations.save(Conversation.builder()
                .type(ConversationType.GENERAL)
                .travellerUserId(user.getId())
                .providerType(type)
                .providerId(providerId)
                .providerUserId(providerUserId)
                .agencyId(agencyId)
                .status(ConversationStatus.OPEN)
                .build());
        ensureParticipant(created.getId(), user.getId(), ParticipantRole.TRAVELLER);
        return threadHeader(created, user);
    }

    @Transactional(readOnly = true)
    public List<Map<String, Object>> listThreads(User user, String scope, Long agencyId, String filter) {
        List<Conversation> rows = new ArrayList<>();
        if ("agency".equalsIgnoreCase(scope) && agencyId != null) {
            requireManager(user, agencyId);
            rows.addAll(conversations.findByAgencyIdOrderByLastActivityAtDesc(agencyId));
        } else {
            rows.addAll(conversations.findByTravellerUserIdOrderByLastActivityAtDesc(user.getId()));
            if (user.getId() != null) {
                rows.addAll(conversations.findByProviderUserIdOrderByLastActivityAtDesc(user.getId()));
            }
            members.findByUserIdAndStatus(user.getId(), com.seaandtea.entity.AgencyVocabulary.MemberStatus.ACTIVE)
                    .ifPresent(member -> {
                        if (member.getRole() != com.seaandtea.entity.AgencyVocabulary.AgencyRole.GUIDE) {
                            rows.addAll(conversations.findByAgencyIdOrderByLastActivityAtDesc(member.getAgency().getId()));
                        } else {
                            conversations.findByAgencyIdOrderByLastActivityAtDesc(member.getAgency().getId()).stream()
                                    .filter(thread -> user.getId().equals(thread.getAssignedUserId()))
                                    .forEach(rows::add);
                        }
                    });
        }
        Map<Long, Conversation> unique = new LinkedHashMap<>();
        for (Conversation row : rows) {
            if (canView(user, row, false)) {
                unique.putIfAbsent(row.getId(), row);
            }
        }
        List<Map<String, Object>> result = new ArrayList<>();
        for (Conversation thread : unique.values()) {
            if (!matchesFilter(user, thread, filter)) continue;
            result.add(summary(thread, user));
        }
        return result;
    }

    @Transactional(readOnly = true)
    public Map<String, Object> getThread(User user, Long id) {
        Conversation thread = requireVisible(user, id);
        return threadHeader(thread, user, true);
    }

    @Transactional(readOnly = true)
    public List<Map<String, Object>> listMessages(User user, Long id, Long before, Long after, int limit) {
        requireVisible(user, id);
        int size = Math.min(Math.max(limit, 1), 50);
        List<Message> rows;
        if (after != null) {
            rows = messages.findByConversationIdAndIdGreaterThanOrderByIdAsc(id, after);
        } else if (before != null) {
            rows = messages.findByConversationIdAndIdLessThanOrderByIdDesc(id, before);
            Collections.reverse(rows);
        } else {
            rows = messages.findByConversationIdOrderByIdAsc(id);
        }
        if (rows.size() > size) {
            rows = after != null ? rows.subList(0, size) : rows.subList(Math.max(0, rows.size() - size), rows.size());
        }
        List<Map<String, Object>> body = new ArrayList<>();
        for (Message message : rows) {
            body.add(messageDto(message));
        }
        return body;
    }

    @Transactional
    public Map<String, Object> send(User user, Long threadId, String body, String clientMessageId, boolean confirmSend) {
        return send(user, threadId, body, clientMessageId, confirmSend, null);
    }

    @Transactional
    public Map<String, Object> send(User user, Long threadId, String body, String clientMessageId, boolean confirmSend,
                                    Map<String, Object> eventContext) {
        Conversation thread = requireVisible(user, threadId);
        if (thread.getStatus() == ConversationStatus.CLOSED) {
            throw new CodedException(409, "THREAD_CLOSED", "This conversation is closed.");
        }
        if (blockedEitherWay(thread, user)) {
            throw new CodedException(409, "THREAD_CLOSED", "This conversation is closed.");
        }
        assertNotRestricted(user);
        String text = body == null ? "" : body.replaceAll("[\\p{Cntrl}&&[^\\n\\t]]", "").trim();
        if (text.isEmpty() || text.length() > 2000) {
            throw new CodedException(422, "INVALID_MESSAGE", "Write between 1 and 2000 characters");
        }
        if (clientMessageId != null && !clientMessageId.isBlank()) {
            Optional<Message> prior = messages.findByConversationIdAndSenderIdAndClientMessageId(threadId, user.getId(), clientMessageId);
            if (prior.isPresent()) {
                return messageDto(prior.get());
            }
        }
        hitRate(user.getId(), "msg-hour-" + threadId, LocalDateTime.now().truncatedTo(ChronoUnit.HOURS), 20, 3600);
        hitRate(user.getId(), "msg-day", LocalDateTime.now().truncatedTo(ChronoUnit.DAYS), 100, 86400);
        Booking booking = thread.getBookingId() == null ? null : bookings.findById(thread.getBookingId()).orElse(null);
        boolean arranged = booking != null && (booking.getStatus() == Booking.BookingStatus.CONFIRMED
                || booking.getStatus() == Booking.BookingStatus.COMPLETED)
                && booking.getArrangedState() != ArrangedState.DISPUTED;
        List<String> flags = ContactDetector.flags(text, booking == null ? null : booking.getReference());
        boolean contact = flags.contains(ContactDetector.PHONE) || flags.contains(ContactDetector.EMAIL)
                || flags.contains(ContactDetector.LINK) || flags.contains(ContactDetector.HANDLE);
        String warning = setting("chat.contactWarning", "WARN");
        if (!arranged && contact && "WARN".equals(warning) && !confirmSend
                && (booking == null || booking.getStatus() == Booking.BookingStatus.PENDING || booking.getStatus() == Booking.BookingStatus.REPLIED)) {
            throw new CodedException(422, "CONTACT_WARNING", "Keep chatting here until your trip is arranged.", flags);
        }
        User receiver = receiverFor(thread, user);
        Message saved = storeUserMessage(thread, user, receiver, text, clientMessageId, false, booking);
        if (eventContext != null && !eventContext.isEmpty()) {
            try {
                saved.setPayloadJson(json.writeValueAsString(eventContext));
                messages.save(saved);
            } catch (Exception ignored) {
                saved.setPayloadJson(null);
            }
        }
        if (!flags.isEmpty()) {
            saved.setFlags(String.join(",", flags));
            messages.save(saved);
            bumpFlags(user.getId());
        }
        if (booking != null && !EnquiryRules.isLegacy(booking)) {
            boolean staff = !user.getId().equals(thread.getTravellerUserId());
            if (staff && booking.getStatus() == Booking.BookingStatus.PENDING) {
                EnquiryRules.staffReply(booking);
                booking.setFirstReplyBy(user.getId());
                recordEvent(booking, "REPLIED", user, "PENDING", "REPLIED", "BOTH");
            }
            if (!staff) {
                Booking.BookingStatus before = booking.getStatus();
                EnquiryRules.reopen(booking);
                if (before != booking.getStatus()) {
                    system(thread, user, receiver, "REOPENED", "{}");
                    recordEvent(booking, "REOPENED", user, before.name(), booking.getStatus().name(), "BOTH");
                }
            }
            booking.setLastActivityAt(LocalDateTime.now());
            bookings.save(booking);
        }
        scheduleMessageMail(thread, receiver == null ? null : receiver.getId());
        return messageDto(saved);
    }

    @Transactional
    public void markRead(User user, Long threadId, Long lastMessageId) {
        Conversation thread = requireVisible(user, threadId);
        ConversationParticipant row = ensureParticipant(threadId, user.getId(),
                user.getId().equals(thread.getTravellerUserId()) ? ParticipantRole.TRAVELLER : ParticipantRole.STAFF);
        long current = row.getLastReadMessageId() == null ? 0 : row.getLastReadMessageId();
        long next = lastMessageId == null ? current : Math.max(current, lastMessageId);
        row.setLastReadMessageId(next);
        row.setLastReadAt(LocalDateTime.now());
        participants.save(row);
    }

    @Transactional(readOnly = true)
    public Map<String, Long> unreadSummary(User user) {
        long total = 0;
        long personal = 0;
        long agency = 0;
        long needsReply = 0;
        for (Map<String, Object> row : listThreads(user, "mine", null, null)) {
            long unread = ((Number) row.getOrDefault("unreadCount", 0)).longValue();
            total += unread;
            if (row.get("agencyId") != null) agency += unread;
            else personal += unread;
            if ("PENDING".equals(row.get("bookingStatus")) && Boolean.TRUE.equals(row.get("staff"))) {
                needsReply++;
            }
        }
        Map<String, Long> body = new LinkedHashMap<>();
        body.put("total", total);
        body.put("personal", personal);
        body.put("agency", agency);
        body.put("needsReply", needsReply);
        return body;
    }

    @Override
    @Transactional
    public void afterLegacyMessage(Message message) {
        if (message.getConversationId() != null) return;
        User left = message.getSender();
        User right = message.getReceiver();
        boolean leftTraveller = left.getRole() == User.UserRole.USER && right.getRole() != User.UserRole.USER;
        boolean rightTraveller = right.getRole() == User.UserRole.USER && left.getRole() != User.UserRole.USER;
        Long travellerId;
        Long otherId;
        if (leftTraveller) {
            travellerId = left.getId();
            otherId = right.getId();
        } else if (rightTraveller) {
            travellerId = right.getId();
            otherId = left.getId();
        } else if (left.getId() <= right.getId()) {
            travellerId = left.getId();
            otherId = right.getId();
        } else {
            travellerId = right.getId();
            otherId = left.getId();
        }
        Guide guide = guides.findByUserId(otherId).orElse(null);
        Conversation thread = conversations.findByTypeAndTravellerUserIdAndProviderTypeAndProviderId(
                ConversationType.GENERAL, travellerId, ProviderType.GUIDE, guide == null ? otherId : guide.getId())
                .orElseGet(() -> conversations.save(Conversation.builder()
                        .type(ConversationType.GENERAL)
                        .travellerUserId(travellerId)
                        .providerType(ProviderType.GUIDE)
                        .providerId(guide == null ? null : guide.getId())
                        .providerUserId(otherId)
                        .status(ConversationStatus.OPEN)
                        .build()));
        message.setConversationId(thread.getId());
        message.setKind(MessageKind.USER);
        messages.save(message);
        thread.setLastMessageId(message.getId());
        thread.setLastMessageAt(message.getCreatedAt());
        thread.setLastActivityAt(message.getCreatedAt());
        conversations.save(thread);
    }

    @Transactional
    public Map<String, Object> transition(User user, Long bookingId, String action, Map<String, Object> body) {
        Booking booking = bookings.findById(bookingId).orElseThrow(() -> new ResourceNotFoundException("Booking", bookingId));
        EnquiryRules.lapseIfDue(booking, EnquiryRules.todayInColombo());
        boolean provider = isProvider(user, booking);
        boolean owner = booking.getTourist() != null && user.getId().equals(booking.getTourist().getId());
        if (!provider && !owner && user.getRole() != User.UserRole.ADMIN) {
            throw new ResourceNotFoundException("Booking", bookingId);
        }
        Booking.BookingStatus from = booking.getStatus();
        Conversation thread = conversations.findByBookingId(booking.getId()).orElse(null);
        switch (action) {
            case "mark-arranged" -> {
                if (!provider) throw new CodedException(403, "FORBIDDEN", "You can't do that");
                EnquiryRules.providerArrange(booking);
                applyArrangeFields(booking, body);
                system(thread, user, booking.getTourist(), "ARRANGEMENT_PROPOSED_BY_PROVIDER", arrangePayload(booking));
                enqueue(booking.getTourist().getId(), booking.getId(), booking.getThreadId(), "N3", "N3:" + booking.getId() + ":" + booking.getVersion(), false);
            }
            case "claim" -> {
                if (!owner) throw new CodedException(403, "FORBIDDEN", "You can't do that");
                EnquiryRules.travellerClaim(booking);
                system(thread, user, providerUser(thread), "ARRANGEMENT_CLAIMED_BY_TRAVELLER", arrangePayload(booking));
            }
            case "confirm-arranged" -> {
                EnquiryRules.confirmArrangement(booking);
                system(thread, user, owner ? providerUser(thread) : booking.getTourist(), "ARRANGEMENT_CONFIRMED", "{}");
            }
            case "dispute" -> {
                if (!owner) throw new CodedException(403, "FORBIDDEN", "You can't do that");
                EnquiryRules.dispute(booking);
                system(thread, user, providerUser(thread), "ARRANGEMENT_DISPUTED", "{}");
                if (thread != null) {
                    report(user, thread.getId(), "NOT_ARRANGED", body == null ? null : String.valueOf(body.getOrDefault("note", "")), null);
                }
            }
            case "complete", "trip-happened" -> {
                EnquiryRules.complete(booking, EnquiryRules.todayInColombo());
                booking.setCompletionSource(owner ? "TRAVELLER" : "PROVIDER");
                system(thread, user, owner ? providerUser(thread) : booking.getTourist(), "COMPLETED", "{}");
            }
            case "not-proceeding", "cancel" -> {
                String code = body == null || body.get("reasonCode") == null ? "OTHER" : body.get("reasonCode").toString();
                EnquiryRules.notProceeding(booking);
                booking.setClosedBy(owner ? ClosedBy.TRAVELLER : ClosedBy.PROVIDER);
                booking.setClosedReasonCode(code);
                booking.setClosedNote(body == null || body.get("note") == null ? null : body.get("note").toString());
                system(thread, user, owner ? providerUser(thread) : booking.getTourist(), "NOT_PROCEEDING", "{\"reason\":\"" + code + "\"}");
                Long notify = owner ? (thread == null ? null : thread.getProviderUserId()) : booking.getTourist().getId();
                enqueue(notify, booking.getId(), booking.getThreadId(), "N5", "N5:" + booking.getId(), EnquiryRules.isLegacy(booking));
            }
            default -> throw new CodedException(400, "UNKNOWN_ACTION", "Unknown action");
        }
        booking.setLastActivityAt(LocalDateTime.now());
        bookings.save(booking);
        recordEvent(booking, action, user, from.name(), booking.getStatus().name(), "BOTH");
        return Map.of(
                "id", booking.getId(),
                "status", booking.getStatus().name(),
                "arrangedState", booking.getArrangedState().name(),
                "reference", booking.getReference() == null ? "" : booking.getReference(),
                "threadId", booking.getThreadId() == null ? 0 : booking.getThreadId());
    }

    @Transactional
    public Map<String, Object> report(User user, Long threadId, String type, String description, Long messageId) {
        Conversation thread = requireVisible(user, threadId);
        ConversationReport report = reports.save(ConversationReport.builder()
                .conversationId(threadId)
                .bookingId(thread.getBookingId())
                .messageId(messageId)
                .reportedBy(user.getId())
                .type(ReportType.valueOf(type))
                .description(description)
                .status(ReportStatus.OPEN)
                .build());
        List<Message> window = messages.findByConversationIdOrderByIdAsc(threadId);
        int center = 0;
        if (messageId != null) {
            for (int i = 0; i < window.size(); i++) {
                if (messageId.equals(window.get(i).getId())) center = i;
            }
        }
        int from = messageId == null ? Math.max(0, window.size() - 50) : Math.max(0, center - 10);
        int to = messageId == null ? window.size() : Math.min(window.size(), center + 11);
        for (Message message : window.subList(from, to)) {
            excerpts.save(ReportExcerpt.builder()
                    .reportId(report.getId())
                    .messageId(message.getId())
                    .senderUserId(message.getSender() == null ? null : message.getSender().getId())
                    .bodySnapshot(message.getMessage())
                    .build());
        }
        return Map.of("id", report.getId(), "status", "OPEN");
    }

    @Transactional
    public void block(User user, Long threadId, boolean on) {
        Conversation thread = requireVisible(user, threadId);
        Long blocked = user.getId().equals(thread.getTravellerUserId()) ? thread.getProviderUserId() : thread.getTravellerUserId();
        BlockerType type = BlockerType.USER;
        Long blockerId = user.getId();
        if (thread.getAgencyId() != null && isManager(user, thread.getAgencyId())) {
            type = BlockerType.AGENCY;
            blockerId = thread.getAgencyId();
        }
        if (!on) {
            blocks.findByBlockerTypeAndBlockerIdAndBlockedUserId(type, blockerId, blocked).ifPresent(blocks::delete);
            return;
        }
        if (blocks.findByBlockerTypeAndBlockerIdAndBlockedUserId(type, blockerId, blocked).isEmpty() && blocked != null) {
            blocks.save(ChatBlock.builder().blockerType(type).blockerId(blockerId).blockedUserId(blocked).build());
        }
    }

    @Transactional
    public Map<String, Object> assign(User user, Long threadId, Long assigneeId) {
        Conversation thread = conversations.findById(threadId).orElseThrow(() -> new ResourceNotFoundException("Thread", threadId));
        if (thread.getAgencyId() == null || !isManager(user, thread.getAgencyId())) {
            throw new CodedException(403, "FORBIDDEN", "You can't assign this chat");
        }
        Long previous = thread.getAssignedUserId();
        thread.setAssignedUserId(assigneeId);
        conversations.save(thread);
        if (previous != null) {
            participants.findByConversationIdAndUserId(threadId, previous).ifPresent(row -> {
                row.setLeftAt(LocalDateTime.now());
                participants.save(row);
            });
        }
        if (assigneeId != null) {
            ensureParticipant(threadId, assigneeId, ParticipantRole.STAFF);
            User assignee = users.findById(assigneeId).orElse(null);
            String name = assignee == null ? "A guide" : assignee.getFirstName();
            system(thread, user, users.findById(thread.getTravellerUserId()).orElse(user),
                    previous == null ? "ENQUIRY_ASSIGNED" : "ENQUIRY_REASSIGNED",
                    "{\"name\":\"" + name + "\"}");
        }
        audits.save(AuditEvent.builder()
                .actorUserId(user.getId())
                .actorRole(user.getRole().name())
                .action("THREAD_ASSIGNED")
                .subjectType("conversation")
                .subjectId(threadId)
                .agencyId(thread.getAgencyId())
                .build());
        return threadHeader(thread, user);
    }

    @Transactional
    public Map<String, Object> sweep() {
        remind();
        deliverOutbox();
        retain();
        return Map.of("ok", true);
    }

    @Transactional(readOnly = true)
    public Map<String, Object> contact(User user, Long bookingId) {
        String mode = setting("contact.reveal", "OFF");
        if (!"AFTER_ARRANGED".equals(mode) && !"PUBLIC".equals(mode)) {
            throw new CodedException(404, "CONTACT_HIDDEN", "Contact details are hidden");
        }
        Booking booking = bookings.findById(bookingId).orElseThrow(() -> new CodedException(404, "CONTACT_HIDDEN", "Contact details are hidden"));
        if (booking.getTourist() == null || !user.getId().equals(booking.getTourist().getId())
                || booking.getArrangedState() != ArrangedState.CONFIRMED_BY_BOTH) {
            throw new CodedException(404, "CONTACT_HIDDEN", "Contact details are hidden");
        }
        audits.save(AuditEvent.builder().actorUserId(user.getId()).actorRole("USER").action("CONTACT_REVEAL")
                .subjectType("booking").subjectId(bookingId).build());
        Map<String, Object> body = new LinkedHashMap<>();
        if (booking.getGuide() != null) {
            body.put("phone", booking.getGuide().getPublicPhone());
            body.put("email", booking.getGuide().getPublicEmail());
        }
        return body;
    }

    public String setting(String key, String fallback) {
        return settings.findById(key).map(AppSetting::getValueJson).map(this::unquote).orElse(fallback);
    }

    @Transactional
    public void putSetting(User admin, String key, String value) {
        if (admin.getRole() != User.UserRole.ADMIN) throw new CodedException(403, "FORBIDDEN", "Admins only");
        AppSetting row = settings.findById(key).orElse(AppSetting.builder().settingKey(key).build());
        row.setValueJson(value);
        row.setUpdatedBy(admin.getId());
        row.setUpdatedAt(LocalDateTime.now());
        settings.save(row);
    }

    private void remind() {
        LocalDate today = EnquiryRules.todayInColombo();
        for (Booking booking : bookings.findAll()) {
            if (EnquiryRules.isLegacy(booking) || booking.getTourist() == null) {
                continue;
            }
            LocalDate trip = booking.getArrangedDate() != null ? booking.getArrangedDate() : booking.getBookingDate();
            if (trip == null) {
                continue;
            }
            if (booking.getStatus() == Booking.BookingStatus.CONFIRMED && trip.equals(today.plusDays(1))
                    && !reminders.existsByBookingIdAndReminderKey(booking.getId(), "N4")) {
                reminders.save(ReminderLog.builder().bookingId(booking.getId()).reminderKey("N4").build());
                enqueue(booking.getTourist().getId(), booking.getId(), booking.getThreadId(), "N4", "N4:" + booking.getId(), false);
            }
            if (booking.getStatus() == Booking.BookingStatus.COMPLETED && trip.plusDays(1).equals(today)
                    && !reminders.existsByBookingIdAndReminderKey(booking.getId(), "N6")) {
                reminders.save(ReminderLog.builder().bookingId(booking.getId()).reminderKey("N6").build());
                enqueue(booking.getTourist().getId(), booking.getId(), booking.getThreadId(), "N6", "N6:" + booking.getId(), false);
            }
        }
    }

    private void deliverOutbox() {
        List<NotificationOutbox> due = outbox.findTop50ByStatusAndNextAttemptAtLessThanEqualOrderByIdAsc(
                OutboxStatus.PENDING, LocalDateTime.now());
        for (NotificationOutbox row : due) {
            if ("N2".equals(row.getTemplate()) && alreadyRead(row)) {
                row.setStatus(OutboxStatus.SKIPPED);
                row.setSkipReason("ALREADY_READ");
                outbox.save(row);
                continue;
            }
            mail.accept(row.getTemplate());
            row.setStatus(OutboxStatus.SKIPPED);
            row.setSkipReason("NO_PROVIDER");
            outbox.save(row);
        }
    }

    private boolean alreadyRead(NotificationOutbox row) {
        if (row.getConversationId() == null || row.getUserId() == null) {
            return false;
        }
        Conversation thread = conversations.findById(row.getConversationId()).orElse(null);
        if (thread == null || thread.getLastMessageId() == null) {
            return false;
        }
        return participants.findByConversationIdAndUserId(row.getConversationId(), row.getUserId())
                .map(person -> person.getLastReadMessageId() != null && person.getLastReadMessageId() >= thread.getLastMessageId())
                .orElse(false);
    }

    private void retain() {
        int months = 24;
        try {
            months = Integer.parseInt(setting("chat.retentionMonths", "24"));
        } catch (NumberFormatException ignored) {
            months = 24;
        }
        LocalDateTime cutoff = LocalDateTime.now().minusMonths(months);
        for (Conversation thread : conversations.findAll()) {
            if (thread.getLastMessageAt() == null || thread.getLastMessageAt().isAfter(cutoff)) continue;
            if (thread.getRetentionHoldUntil() != null && thread.getRetentionHoldUntil().isAfter(LocalDateTime.now())) continue;
            for (Message message : messages.findByConversationIdOrderByIdAsc(thread.getId())) {
                if (message.getDeletedAt() != null) continue;
                message.setMessage("");
                message.setDeletedAt(LocalDateTime.now());
                message.setDeletedReason("RETENTION");
                messages.save(message);
            }
        }
    }

    private Message storeUserMessage(Conversation thread, User sender, User receiver, String text, String clientId, boolean fromEnquiry, Booking booking) {
        Message message = Message.builder()
                .sender(sender)
                .receiver(receiver == null ? sender : receiver)
                .message(text)
                .isRead(false)
                .conversationId(thread.getId())
                .kind(MessageKind.USER)
                .clientMessageId(clientId)
                .booking(booking)
                .build();
        message = messages.save(message);
        touch(thread, message);
        ensureParticipant(thread.getId(), sender.getId(),
                sender.getId().equals(thread.getTravellerUserId()) ? ParticipantRole.TRAVELLER : ParticipantRole.STAFF);
        return message;
    }

    private void storeSystem(Conversation thread, User sender, User receiver, String event, String payload, MessageKind kind) {
        Message message = Message.builder()
                .sender(sender)
                .receiver(receiver == null ? sender : receiver)
                .message("")
                .isRead(false)
                .conversationId(thread.getId())
                .kind(kind)
                .systemEventType(event)
                .payloadJson(payload)
                .build();
        message = messages.save(message);
        touch(thread, message);
    }

    private void system(Conversation thread, User actor, User other, String event, String payload) {
        if (thread == null || actor == null) return;
        storeSystem(thread, actor, other == null ? actor : other, event, payload, MessageKind.SYSTEM);
    }

    private void touch(Conversation thread, Message message) {
        thread.setLastMessageId(message.getId());
        thread.setLastMessageAt(message.getCreatedAt());
        thread.setLastActivityAt(message.getCreatedAt() == null ? LocalDateTime.now() : message.getCreatedAt());
        conversations.save(thread);
    }

    private ConversationParticipant ensureParticipant(Long threadId, Long userId, ParticipantRole role) {
        return participants.findByConversationIdAndUserId(threadId, userId).orElseGet(() ->
                participants.save(ConversationParticipant.builder()
                        .conversationId(threadId)
                        .userId(userId)
                        .role(role)
                        .joinedAt(LocalDateTime.now())
                        .showReadReceipts(true)
                        .build()));
    }

    private Conversation requireVisible(User user, Long id) {
        Conversation thread = conversations.findById(id).orElseThrow(() -> new ResourceNotFoundException("Thread", id));
        if (!canView(user, thread, false)) {
            throw new ResourceNotFoundException("Thread", id);
        }
        return thread;
    }

    private boolean canView(User user, Conversation thread, boolean adminReport) {
        if (user == null || thread == null) return false;
        if (adminReport && user.getRole() == User.UserRole.ADMIN) return true;
        if (user.getId().equals(thread.getTravellerUserId())) return true;
        if (user.getRole() == User.UserRole.ADMIN) return false;
        if (thread.getAgencyId() == null) {
            return user.getId().equals(thread.getProviderUserId());
        }
        Optional<AgencyMember> member = members.findByUserIdAndStatus(user.getId(), com.seaandtea.entity.AgencyVocabulary.MemberStatus.ACTIVE);
        if (member.isEmpty() || member.get().getAgency() == null || !thread.getAgencyId().equals(member.get().getAgency().getId())) {
            return user.getId().equals(thread.getProviderUserId());
        }
        if (member.get().getRole() != com.seaandtea.entity.AgencyVocabulary.AgencyRole.GUIDE) return true;
        return user.getId().equals(thread.getAssignedUserId());
    }

    private boolean isProvider(User user, Booking booking) {
        if (booking.getGuide() != null && booking.getGuide().getUser() != null
                && user.getId().equals(booking.getGuide().getUser().getId())) return true;
        if (booking.getAgency() != null && isManager(user, booking.getAgency().getId())) return true;
        return booking.getAssignedGuide() != null && booking.getAssignedGuide().getUser() != null
                && user.getId().equals(booking.getAssignedGuide().getUser().getId());
    }

    private boolean isManager(User user, Long agencyId) {
        return members.findByUserIdAndStatus(user.getId(), com.seaandtea.entity.AgencyVocabulary.MemberStatus.ACTIVE)
                .filter(member -> member.getAgency() != null && agencyId.equals(member.getAgency().getId()))
                .filter(member -> member.getRole() != com.seaandtea.entity.AgencyVocabulary.AgencyRole.GUIDE)
                .isPresent();
    }

    private void requireManager(User user, Long agencyId) {
        if (!isManager(user, agencyId) && user.getRole() != User.UserRole.ADMIN) {
            throw new ResourceNotFoundException("Agency", agencyId);
        }
    }

    private User requireUser(String email) {
        return users.findByEmail(email).orElseThrow(() -> new ResourceNotFoundException("User not found"));
    }

    private User providerUser(Conversation thread) {
        if (thread == null || thread.getProviderUserId() == null) return null;
        return users.findById(thread.getProviderUserId()).orElse(null);
    }

    private User receiverFor(Conversation thread, User sender) {
        if (sender.getId().equals(thread.getTravellerUserId())) return providerUser(thread);
        return users.findById(thread.getTravellerUserId()).orElse(null);
    }

    private boolean blocked(User traveller, Tour tour) {
        Long guideUser = tour.getGuide() != null && tour.getGuide().getUser() != null ? tour.getGuide().getUser().getId() : null;
        Long agencyId = tour.getAgency() == null ? null : tour.getAgency().getId();
        return isBlockedPair(traveller.getId(), guideUser, agencyId);
    }

    private boolean blockedEitherWay(Conversation thread, User user) {
        return isBlockedPair(thread.getTravellerUserId(), thread.getProviderUserId(), thread.getAgencyId());
    }

    private boolean isBlockedPair(Long a, Long b, Long agencyId) {
        if (a != null && b != null) {
            if (blocks.findByBlockerTypeAndBlockerIdAndBlockedUserId(BlockerType.USER, a, b).isPresent()) return true;
            if (blocks.findByBlockerTypeAndBlockerIdAndBlockedUserId(BlockerType.USER, b, a).isPresent()) return true;
        }
        if (agencyId != null && a != null) {
            return blocks.findByBlockerTypeAndBlockerIdAndBlockedUserId(BlockerType.AGENCY, agencyId, a).isPresent();
        }
        return false;
    }

    private void assertNotRestricted(User user) {
        counters.findById(user.getId()).ifPresent(counter -> {
            if (counter.getRestrictedUntil() != null && counter.getRestrictedUntil().isAfter(LocalDateTime.now())) {
                throw new CodedException(403, "RESTRICTED", "You can't send messages right now");
            }
        });
    }

    private void bumpFlags(Long userId) {
        UserChatCounter counter = counters.findById(userId).orElse(UserChatCounter.builder().userId(userId).flaggedCount7d(0).reportsAgainst(0).blocksReceived(0).build());
        counter.setFlaggedCount7d((counter.getFlaggedCount7d() == null ? 0 : counter.getFlaggedCount7d()) + 1);
        counters.save(counter);
        if (counter.getFlaggedCount7d() >= 5) {
            reports.save(ConversationReport.builder().conversationId(0L).reportedBy(null).type(ReportType.AUTO_FLAG).status(ReportStatus.OPEN).description("Repeated contact flags").build());
        }
    }

    private void hitRate(Long userId, String key, LocalDateTime window, int limit, int retryAfter) {
        ChatRateBucket bucket = rates.findByUserIdAndBucketKeyAndWindowStart(userId, key, window)
                .orElse(ChatRateBucket.builder().userId(userId).bucketKey(key).windowStart(window).hitCount(0).build());
        int count = bucket.getHitCount() == null ? 0 : bucket.getHitCount();
        if (count >= limit) {
            throw new CodedException(429, "RATE_LIMITED", "You've sent a lot of enquiries today. Try again tomorrow.", List.of(), retryAfter);
        }
        bucket.setHitCount(count + 1);
        rates.save(bucket);
    }

    private void scheduleMessageMail(Conversation thread, Long recipientId) {
        if (recipientId == null) return;
        LocalDateTime bucket = LocalDateTime.now().truncatedTo(ChronoUnit.HOURS);
        int minute = LocalDateTime.now().getMinute() < 15 ? 0 : LocalDateTime.now().getMinute() < 30 ? 15 : LocalDateTime.now().getMinute() < 45 ? 30 : 45;
        String key = "N2:" + thread.getId() + ":" + recipientId + ":" + bucket.toLocalDate() + "T" + bucket.getHour() + ":" + minute;
        if (outbox.findByDedupeKey(key).isPresent()) return;
        outbox.save(NotificationOutbox.builder()
                .userId(recipientId)
                .conversationId(thread.getId())
                .bookingId(thread.getBookingId())
                .template("N2")
                .payloadJson("{\"disclaimer\":\"" + SHORT_DISCLAIMER + "\"}")
                .status(OutboxStatus.PENDING)
                .dedupeKey(key)
                .nextAttemptAt(LocalDateTime.now().plusMinutes(15))
                .build());
    }

    private void enqueue(Long userId, Long bookingId, Long threadId, String template, String key, boolean legacy) {
        if (userId == null || legacy) return;
        if (outbox.findByDedupeKey(key).isPresent()) return;
        outbox.save(NotificationOutbox.builder()
                .userId(userId)
                .bookingId(bookingId)
                .conversationId(threadId)
                .template(template)
                .payloadJson("{\"disclaimer\":\"" + SHORT_DISCLAIMER + "\"}")
                .status(OutboxStatus.PENDING)
                .dedupeKey(key)
                .nextAttemptAt(LocalDateTime.now())
                .build());
    }

    private void recordEvent(Booking booking, String type, User actor, String from, String to, String visibility) {
        events.save(BookingEvent.builder()
                .bookingId(booking.getId())
                .type(type)
                .actorUserId(actor == null ? null : actor.getId())
                .actorRole(actor == null || actor.getRole() == null ? null : actor.getRole().name())
                .fromStatus(from)
                .toStatus(to)
                .visibility(visibility)
                .build());
    }

    private String uniqueReference() {
        for (int i = 0; i < 8; i++) {
            String code = ReferenceCodes.next();
            if (bookings.findByReference(code).isEmpty()) return code;
        }
        throw new DataIntegrityViolationException("reference");
    }

    private String cardJson(Booking booking, Tour tour, BookingCreateRequest request) {
        try {
            Map<String, Object> payload = new LinkedHashMap<>();
            payload.put("reference", booking.getReference());
            payload.put("tourId", tour.getId());
            payload.put("tourTitle", tour.getTitle());
            payload.put("dateISO", booking.getBookingDate() == null ? null : booking.getBookingDate().toString());
            payload.put("adults", booking.getAdults());
            payload.put("children", booking.getChildren());
            payload.put("pickupLocation", booking.getPickupLocation());
            payload.put("languagePref", booking.getLanguagePref());
            payload.put("disclaimerVersion", 1);
            if (request != null && request.getEventSlug() != null) payload.put("eventSlug", request.getEventSlug());
            if (request != null && request.getEventName() != null) payload.put("eventName", request.getEventName());
            if (request != null && request.getEventDates() != null) payload.put("eventDates", request.getEventDates());
            return json.writeValueAsString(payload);
        } catch (Exception ex) {
            return "{}";
        }
    }

    private void applyArrangeFields(Booking booking, Map<String, Object> body) {
        if (body == null) return;
        if (body.get("arrangedDate") != null) booking.setArrangedDate(LocalDate.parse(body.get("arrangedDate").toString()));
        if (body.get("note") != null) booking.setArrangedNote(body.get("note").toString());
        if (body.get("agreedTotal") != null) booking.setAgreedTotal(new BigDecimal(body.get("agreedTotal").toString()));
        if (body.get("agreedCurrency") != null) booking.setAgreedCurrency(body.get("agreedCurrency").toString());
    }

    private String arrangePayload(Booking booking) {
        return "{\"date\":\"" + (booking.getArrangedDate() == null ? "" : booking.getArrangedDate()) + "\",\"note\":\""
                + (booking.getArrangedNote() == null ? "" : booking.getArrangedNote().replace("\"", "'")) + "\"}";
    }

    private Map<String, Object> summary(Conversation thread, User user) {
        Map<String, Object> row = threadHeader(thread, user);
        Message last = thread.getLastMessageId() == null ? null : messages.findById(thread.getLastMessageId()).orElse(null);
        String preview = "";
        if (last != null && last.getKind() == MessageKind.USER && last.getMessage() != null) {
            preview = last.getMessage().length() > 120 ? last.getMessage().substring(0, 120) : last.getMessage();
        } else if (last != null && last.getSystemEventType() != null) {
            preview = last.getSystemEventType();
        }
        row.put("preview", preview);
        ConversationParticipant mine = participants.findByConversationIdAndUserId(thread.getId(), user.getId()).orElse(null);
        long read = mine == null || mine.getLastReadMessageId() == null ? 0 : mine.getLastReadMessageId();
        row.put("unreadCount", messages.countByConversationIdAndIdGreaterThanAndSenderIdNot(thread.getId(), read, user.getId()));
        return row;
    }

    private Map<String, Object> threadHeader(Conversation thread, User user) {
        return threadHeader(thread, user, false);
    }

    private Map<String, Object> threadHeader(Conversation thread, User user, boolean detail) {
        Map<String, Object> row = new LinkedHashMap<>();
        row.put("id", thread.getId());
        row.put("type", thread.getType().name());
        row.put("agencyId", thread.getAgencyId());
        row.put("status", thread.getStatus().name());
        row.put("assignedUserId", thread.getAssignedUserId());
        row.put("canReply", thread.getStatus() == ConversationStatus.OPEN);
        row.put("lastMessageAt", thread.getLastMessageAt());
        boolean staff = !user.getId().equals(thread.getTravellerUserId());
        row.put("staff", staff);
        Booking booking = thread.getBookingId() == null ? null : bookings.findById(thread.getBookingId()).orElse(null);
        Tour tour = null;
        if (booking != null) {
            row.put("reference", booking.getReference());
            row.put("bookingId", booking.getId());
            row.put("bookingStatus", booking.getStatus().name());
            row.put("arrangedState", booking.getArrangedState() == null ? "NONE" : booking.getArrangedState().name());
            row.put("bookingDate", booking.getBookingDate());
            row.put("adults", booking.getAdults());
            row.put("children", booking.getChildren());
            row.put("partySize", booking.getNumberOfPeople());
            tour = booking.getTour();
            if (tour != null) {
                row.put("tourId", tour.getId());
                row.put("tourTitle", tour.getTitle());
                row.put("destination", tour.getDestination());
                if (tour.getDurationHours() != null && tour.getDurationHours() > 0) {
                    int days = Math.max(1, (tour.getDurationHours() + 23) / 24);
                    row.put("durationHours", tour.getDurationHours());
                    row.put("durationDays", days);
                    if (booking.getBookingDate() != null && days > 1) {
                        row.put("bookingEndDate", booking.getBookingDate().plusDays(days - 1));
                    }
                }
                if (detail) {
                    row.put("tourImageUrl", primaryImage(tour));
                    row.put("itinerary", itineraryDays(tour));
                }
            }
            if (booking.getAgency() != null) {
                row.put("agencyName", booking.getAgency().getName());
            }
            if (detail) putGuideCard(row, guideFor(booking), tour);
        }
        decorateCounterpart(row, thread, staff, detail);
        return row;
    }

    private void decorateCounterpart(Map<String, Object> row, Conversation thread, boolean staff, boolean detail) {
        User other = staff ? users.findById(thread.getTravellerUserId()).orElse(null) : providerUser(thread);
        String fallback = staff ? "Traveller" : "Guide";
        row.put("counterpartName", fullName(other) == null ? fallback : fullName(other));
        if (other != null) {
            row.put("counterpartAvatar", other.getProfilePictureUrl());
            row.put("counterpartUserId", other.getId());
        }
        row.put("counterpartRole", staff ? "Traveller" : (thread.getProviderType() == ProviderType.AGENCY ? "Agency" : "Local Guide"));
        String org = row.get("agencyName") == null ? null : row.get("agencyName").toString();
        if (org == null && thread.getAgencyId() != null) {
            org = agencies.findById(thread.getAgencyId()).map(Agency::getName).orElse(null);
            if (org != null) row.put("agencyName", org);
        }
        if (!staff && other != null) {
            Guide guide = guides.findByUserId(other.getId()).orElse(null);
            if (guide != null) {
                row.put("counterpartVerified", guide.getVerificationStatus() == Guide.VerificationStatus.VERIFIED);
                row.put("counterpartGuideId", guide.getId());
                if (org == null && guide.getCompanyName() != null && !guide.getCompanyName().isBlank()) {
                    org = guide.getCompanyName().trim();
                }
                if (detail) {
                    row.put("counterpartRating", guide.getAverageRating());
                    row.put("counterpartReviewCount", guide.getTotalReviews());
                    row.put("counterpartLocation", other.getLocation());
                    if (guide.getPublicPhone() != null && !guide.getPublicPhone().isBlank()) {
                        row.put("counterpartPhone", guide.getPublicPhone().trim());
                    }
                    List<String> languages = languageNames(guide);
                    if (!languages.isEmpty()) row.put("counterpartLanguages", languages);
                }
            }
        }
        if (org != null) row.put("counterpartOrg", org);
    }

    private Guide guideFor(Booking booking) {
        if (booking.getAssignedGuide() != null) return booking.getAssignedGuide();
        return booking.getGuide();
    }

    private void putGuideCard(Map<String, Object> row, Guide guide, Tour tour) {
        if (guide == null) return;
        row.put("guideId", guide.getId());
        row.put("guideRating", guide.getAverageRating());
        row.put("guideReviewCount", guide.getTotalReviews());
        row.put("guideVerified", guide.getVerificationStatus() == Guide.VerificationStatus.VERIFIED);
        row.put("guideCompany", guide.getCompanyName());
        User person = guide.getUser();
        String location = null;
        if (person != null) {
            row.put("guideName", fullName(person));
            row.put("guideAvatar", person.getProfilePictureUrl());
            location = person.getLocation();
        }
        if ((location == null || location.isBlank()) && tour != null) location = tour.getDestination();
        row.put("guideLocation", location);
        List<String> languages = languageNames(guide);
        if (languages.isEmpty() && tour != null && tour.getLanguages() != null) {
            for (String language : tour.getLanguages()) {
                if (language != null && !language.isBlank()) languages.add(language);
            }
        }
        if (!languages.isEmpty()) row.put("guideLanguages", languages);
    }

    private List<String> languageNames(Guide guide) {
        List<String> languages = new ArrayList<>();
        if (guide.getLanguages() == null) return languages;
        for (GuideLanguage language : guide.getLanguages()) {
            if (language.getLanguage() != null && !language.getLanguage().isBlank()) languages.add(language.getLanguage());
        }
        return languages;
    }

    private String primaryImage(Tour tour) {
        if (tour.getImages() == null || tour.getImages().isEmpty()) return null;
        for (TourImage image : tour.getImages()) {
            if (Boolean.TRUE.equals(image.getIsPrimary()) && image.getImageUrl() != null && !image.getImageUrl().isBlank()) {
                return image.getImageUrl();
            }
        }
        return tour.getImages().get(0).getImageUrl();
    }

    private List<Map<String, Object>> itineraryDays(Tour tour) {
        List<Map<String, Object>> days = new ArrayList<>();
        if (tour.getItinerary() == null) return days;
        int count = 0;
        for (TourItineraryDay day : tour.getItinerary()) {
            if (count >= 14) break;
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("day", day.getDay() == null ? count + 1 : day.getDay());
            item.put("title", day.getTitle());
            days.add(item);
            count++;
        }
        return days;
    }

    private static String fullName(User user) {
        if (user == null) return null;
        String name = ((user.getFirstName() == null ? "" : user.getFirstName()) + " "
                + (user.getLastName() == null ? "" : user.getLastName())).trim();
        return name.isEmpty() ? null : name;
    }

    private Map<String, Object> messageDto(Message message) {
        Map<String, Object> row = new LinkedHashMap<>();
        row.put("id", message.getId());
        row.put("senderId", message.getSender() == null ? null : message.getSender().getId());
        row.put("senderName", message.getSender() == null ? null : message.getSender().getFirstName());
        row.put("body", message.getDeletedAt() == null ? message.getMessage() : "");
        row.put("kind", message.getKind() == null ? "USER" : message.getKind().name());
        row.put("systemEventType", message.getSystemEventType());
        row.put("payloadJson", message.getPayloadJson());
        row.put("flags", message.getFlags());
        row.put("createdAt", message.getCreatedAt());
        row.put("deleted", message.getDeletedAt() != null);
        return row;
    }

    private boolean matchesFilter(User user, Conversation thread, String filter) {
        if (filter == null || filter.isBlank() || "all".equalsIgnoreCase(filter)) return true;
        if ("unassigned".equalsIgnoreCase(filter)) return thread.getAssignedUserId() == null;
        if ("mine".equalsIgnoreCase(filter)) return user.getId().equals(thread.getAssignedUserId());
        if ("needsReply".equalsIgnoreCase(filter)) {
            Booking booking = thread.getBookingId() == null ? null : bookings.findById(thread.getBookingId()).orElse(null);
            return booking != null && booking.getStatus() == Booking.BookingStatus.PENDING && !user.getId().equals(thread.getTravellerUserId());
        }
        return true;
    }

    private String unquote(String value) {
        if (value == null) return null;
        String trimmed = value.trim();
        if (trimmed.startsWith("\"") && trimmed.endsWith("\"") && trimmed.length() >= 2) {
            return trimmed.substring(1, trimmed.length() - 1);
        }
        return trimmed;
    }

    private static String trimToNull(String value) {
        if (value == null) return null;
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }

    public record EnquiryResult(BookingResponse booking, boolean existing) {
    }
}
