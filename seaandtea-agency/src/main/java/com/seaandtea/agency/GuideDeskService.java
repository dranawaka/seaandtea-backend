package com.seaandtea.agency;

import com.seaandtea.entity.*;
import com.seaandtea.entity.AgencyVocabulary.*;
import com.seaandtea.entity.Booking.BookingStatus;
import com.seaandtea.entity.Booking.PaymentStatus;
import com.seaandtea.enquiry.EnquiryPlatform;
import com.seaandtea.exception.CodedException;
import com.seaandtea.exception.ConflictException;
import com.seaandtea.exception.ResourceNotFoundException;
import com.seaandtea.repository.*;
import com.seaandtea.service.FileUploadService;
import com.seaandtea.service.SplitRecorder;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.*;

@Service
@RequiredArgsConstructor
public class GuideDeskService {

    private final GuideRepository guides;
    private final BookingRepository bookings;
    private final BookingSplitRepository splits;
    private final AvailabilityBlockRepository blocks;
    private final ReviewRepository reviews;
    private final GuideLicenceRepository licences;
    private final SplitRecorder splitRecorder;
    private final FileUploadService uploads;
    private final AgencyAccessService access;

    @Autowired(required = false)
    private EnquiryPlatform enquiries;

    @Value("${bookings.provider-sees-traveller-contact:false}")
    private boolean showTravellerContact;

    @Value("${ledger.enabled:false}")
    private boolean ledgerEnabled;

    @Transactional(readOnly = true)
    public List<Map<String, Object>> myBookings(User user, String status, LocalDate from, LocalDate to, String q) {
        Guide guide = requireGuide(user);
        List<Booking> rows = new ArrayList<>(bookings.findByGuideId(guide.getId()));
        bookings.findByAssignedGuideId(guide.getId()).stream()
                .filter(row -> rows.stream().noneMatch(existing -> existing.getId().equals(row.getId())))
                .forEach(rows::add);
        return rows.stream()
                .filter(row -> row.getAgency() == null || (row.getAssignedGuide() != null && guide.getId().equals(row.getAssignedGuide().getId())) || guide.getId().equals(row.getGuide().getId()))
                .filter(row -> status == null || status.isBlank() || row.getStatus().name().equalsIgnoreCase(status))
                .filter(row -> from == null || (row.getBookingDate() != null && !row.getBookingDate().isBefore(from)))
                .filter(row -> to == null || (row.getBookingDate() != null && !row.getBookingDate().isAfter(to)))
                .filter(row -> q == null || q.isBlank() || matches(row, q))
                .filter(row -> visibleToGuide(guide, row))
                .map(row -> toProvider(row, false))
                .toList();
    }

    @Transactional(readOnly = true)
    public List<Map<String, Object>> agencyBookings(Long agencyId) {
        return bookings.findByAgencyId(agencyId).stream()
                .map(row -> toProvider(row, true))
                .toList();
    }

    @Transactional(readOnly = true)
    public Map<String, Object> manage(User user, Long bookingId) {
        return toProvider(editable(user, bookingId), staffSeesTotals(user));
    }

    @Transactional
    public Map<String, Object> confirm(User user, Long bookingId) {
        if (enquiries != null && enquiries.enabled()) {
            return enquiries.transition(user, bookingId, "mark-arranged", Map.of());
        }
        Booking booking = editable(user, bookingId);
        if (booking.getStatus() != BookingStatus.PENDING) {
            throw new ConflictException("This booking changed");
        }
        booking.setStatus(BookingStatus.CONFIRMED);
        bookings.save(booking);
        if (ledgerEnabled) {
            splitRecorder.recordConfirmed(booking);
        }
        return toProvider(booking, staffSeesTotals(user));
    }

    @Transactional
    public Map<String, Object> decline(User user, Long bookingId, String reason) {
        if (reason == null || reason.isBlank()) {
            throw new IllegalArgumentException("A reason is required");
        }
        if (enquiries != null && enquiries.enabled()) {
            Map<String, Object> body = new LinkedHashMap<>();
            body.put("reasonCode", "OTHER");
            body.put("note", reason.trim());
            return enquiries.transition(user, bookingId, "not-proceeding", body);
        }
        Booking booking = editable(user, bookingId);
        if (booking.getStatus() != BookingStatus.PENDING) {
            throw new ConflictException("This booking changed");
        }
        booking.setStatus(BookingStatus.DECLINED);
        booking.setDeclineReason(reason.trim());
        bookings.save(booking);
        if (ledgerEnabled) {
            splitRecorder.voidLatest(booking.getId());
        }
        return toProvider(booking, staffSeesTotals(user));
    }

    @Transactional
    public Map<String, Object> complete(User user, Long bookingId) {
        if (enquiries != null && enquiries.enabled()) {
            return enquiries.transition(user, bookingId, "complete", Map.of());
        }
        Booking booking = editable(user, bookingId);
        if (booking.getStatus() != BookingStatus.CONFIRMED) {
            throw new ConflictException("This booking changed");
        }
        booking.setStatus(BookingStatus.COMPLETED);
        bookings.save(booking);
        return toProvider(booking, staffSeesTotals(user));
    }

    @Transactional
    public Map<String, Object> markPaid(User user, Long bookingId) {
        throw new CodedException(410, "FEATURE_REMOVED", "On-site payment is not available");
    }

    @Transactional(readOnly = true)
    public Map<String, Object> calendar(User user, LocalDate from, LocalDate to) {
        Guide guide = requireGuide(user);
        LocalDate start = from == null ? LocalDate.now().withDayOfMonth(1) : from;
        LocalDate end = to == null ? start.plusMonths(1) : to;
        List<Map<String, Object>> items = myBookings(user, null, start, end, null);
        List<AvailabilityBlock> mine = blocks.findByGuideIdAndEndDateGreaterThanEqualAndStartDateLessThanEqual(guide.getId(), start, end);
        return Map.of("bookings", items, "blocks", mine.stream().map(this::block).toList());
    }

    @Transactional
    public Map<String, Object> addBlock(User user, LocalDate start, LocalDate end, LocalTime startTime, LocalTime endTime, String type, String note) {
        Guide guide = requireGuide(user);
        if (start == null || end == null || end.isBefore(start)) {
            throw new IllegalArgumentException("Choose a valid date range");
        }
        AvailabilityBlock block = blocks.save(AvailabilityBlock.builder()
                .guide(guide)
                .startDate(start)
                .endDate(end)
                .startTime(startTime)
                .endTime(endTime)
                .type(type == null ? BlockType.OTHER : BlockType.valueOf(type))
                .note(note)
                .createdByUserId(user.getId())
                .build());
        boolean overlap = bookings.findByGuideId(guide.getId()).stream().anyMatch(booking ->
                booking.getStatus() == BookingStatus.CONFIRMED
                        && booking.getBookingDate() != null
                        && !booking.getBookingDate().isBefore(start)
                        && !booking.getBookingDate().isAfter(end));
        Map<String, Object> body = new LinkedHashMap<>(block(block));
        body.put("overlapsBooking", overlap);
        return body;
    }

    @Transactional
    public void deleteBlock(User user, Long id) {
        Guide guide = requireGuide(user);
        AvailabilityBlock block = blocks.findById(id).orElseThrow(() -> new ResourceNotFoundException("Block not found"));
        if (!guide.getId().equals(block.getGuide().getId())) {
            throw new AccessDeniedException("You cannot do that");
        }
        blocks.delete(block);
    }

    @Transactional(readOnly = true)
    public Map<String, Object> earnings(User user, LocalDate from, LocalDate to) {
        Guide guide = requireGuide(user);
        List<BookingSplit> rows = splits.findByGuideProfileId(guide.getId()).stream()
                .filter(split -> split.getStatus() != SplitStatus.VOID)
                .toList();
        BigDecimal share = rows.stream().map(BookingSplit::getGuideAmount).filter(Objects::nonNull).reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal gross = rows.stream().map(BookingSplit::getGrossAmount).filter(Objects::nonNull).reduce(BigDecimal.ZERO, BigDecimal::add);
        List<Map<String, Object>> table = rows.stream().map(split -> {
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("bookingId", split.getBookingId());
            row.put("currency", split.getCurrency());
            row.put("grossAmount", split.getGrossAmount());
            row.put("guideAmount", split.getGuideAmount());
            row.put("status", split.getStatus().name());
            row.put("ruleSource", split.getRuleSource() == null ? null : split.getRuleSource().name());
            return row;
        }).toList();
        return Map.of(
                "currency", "USD",
                "bookedValue", gross,
                "yourShare", share,
                "rows", table
        );
    }

    @Transactional(readOnly = true)
    public List<Map<String, Object>> myReviews(User user) {
        Guide guide = requireGuide(user);
        return reviews.findByGuideIdOrderByCreatedAtDesc(guide.getId(), org.springframework.data.domain.PageRequest.of(0, 50))
                .getContent().stream().map(review -> {
                    Map<String, Object> row = new LinkedHashMap<>();
                    row.put("id", review.getId());
                    row.put("rating", review.getRating());
                    row.put("comment", review.getComment());
                    row.put("createdAt", review.getCreatedAt());
                    return row;
                }).toList();
    }

    @Transactional
    public GuideLicence addLicence(User user, String category, String number, LocalDate expires, boolean showNumber, MultipartFile file) {
        Guide guide = requireGuide(user);
        String key = file == null ? null : uploads.uploadPrivate(file, "licence/" + guide.getId());
        return licences.save(GuideLicence.builder()
                .guide(guide)
                .category(GuideLicenceCategory.valueOf(category))
                .licenceNumber(number)
                .expiresOn(expires)
                .showNumberPublicly(showNumber)
                .fileUrl(key)
                .status(DocStatus.PENDING)
                .build());
    }

    @Transactional(readOnly = true)
    public List<Map<String, Object>> myLicences(User user) {
        Guide guide = requireGuide(user);
        return licences.findByGuideId(guide.getId()).stream().map(licence -> {
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("id", licence.getId());
            row.put("category", licence.getCategory().name());
            row.put("status", licence.getStatus().name());
            row.put("expiresOn", licence.getExpiresOn());
            row.put("showNumberPublicly", Boolean.TRUE.equals(licence.getShowNumberPublicly()));
            row.put("rejectReason", licence.getRejectReason());
            if (Boolean.TRUE.equals(licence.getShowNumberPublicly())) {
                row.put("licenceNumber", licence.getLicenceNumber());
            }
            return row;
        }).toList();
    }

    @Transactional
    public void deleteLicence(User user, Long id) {
        Guide guide = requireGuide(user);
        GuideLicence licence = licences.findById(id).orElseThrow(() -> new ResourceNotFoundException("Licence not found"));
        if (!guide.getId().equals(licence.getGuide().getId())) {
            throw new AccessDeniedException("You cannot do that");
        }
        licences.delete(licence);
    }

    @Transactional
    public Guide updatePublicContact(User user, String phone, String phone2, String email, String website, String address, String company) {
        Guide guide = requireGuide(user);
        guide.setPublicPhone(phone);
        guide.setPublicPhoneSecondary(phone2);
        guide.setPublicEmail(email);
        guide.setWebsite(website);
        guide.setAddress(address);
        guide.setCompanyName(company);
        return guides.save(guide);
    }

    public Guide requireGuide(User user) {
        return guides.findByUserId(user.getId()).orElseThrow(() -> new ResourceNotFoundException("Guide profile not found"));
    }

    private boolean visibleToGuide(Guide guide, Booking booking) {
        if (booking.getAgency() == null) {
            return booking.getGuide() != null && guide.getId().equals(booking.getGuide().getId());
        }
        return booking.getAssignedGuide() != null && guide.getId().equals(booking.getAssignedGuide().getId());
    }

    private Booking editable(User user, Long bookingId) {
        Booking booking = bookings.findById(bookingId).orElseThrow(() -> new ResourceNotFoundException("Booking not found"));
        if (user.getRole() == User.UserRole.ADMIN) {
            return booking;
        }
        Guide guide = guides.findByUserId(user.getId()).orElse(null);
        var membership = access.activeMembership(user);
        if (booking.getAgency() != null && membership.isPresent()
                && booking.getAgency().getId().equals(membership.get().getAgency().getId())
                && (membership.get().getRole() == AgencyRole.OWNER || membership.get().getRole() == AgencyRole.MANAGER)) {
            return booking;
        }
        if (guide != null && visibleToGuide(guide, booking)) {
            return booking;
        }
        throw new ResourceNotFoundException("Booking not found");
    }

    private boolean staffSeesTotals(User user) {
        return access.activeMembership(user)
                .map(member -> member.getRole() == AgencyRole.OWNER || member.getRole() == AgencyRole.MANAGER)
                .orElse(false);
    }

    private boolean matches(Booking booking, String q) {
        String needle = q.toLowerCase(Locale.ROOT);
        String name = booking.getTourist() == null ? "" : (booking.getTourist().getFirstName() + " " + booking.getTourist().getLastName());
        String title = booking.getTour() == null ? "" : booking.getTour().getTitle();
        return name.toLowerCase(Locale.ROOT).contains(needle) || (title != null && title.toLowerCase(Locale.ROOT).contains(needle));
    }

    private Map<String, Object> toProvider(Booking booking, boolean agencyTotals) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("id", booking.getId());
        body.put("tourId", booking.getTour() == null ? null : booking.getTour().getId());
        body.put("tourTitle", booking.getTour() == null ? null : booking.getTour().getTitle());
        body.put("bookingDate", booking.getBookingDate());
        body.put("startTime", booking.getStartTime());
        body.put("endTime", booking.getEndTime());
        body.put("numberOfPeople", booking.getNumberOfPeople());
        body.put("totalAmount", booking.getTotalAmount());
        body.put("currency", "USD");
        body.put("status", booking.getStatus().name());
        body.put("reference", booking.getReference());
        body.put("threadId", booking.getThreadId());
        body.put("arrangedState", booking.getArrangedState() == null ? "NONE" : booking.getArrangedState().name());
        body.put("paymentStatus", booking.getPaymentStatus().name());
        body.put("specialRequests", booking.getSpecialRequests());
        if (booking.getTourist() != null) {
            body.put("touristFirstName", booking.getTourist().getFirstName());
            body.put("touristUserId", booking.getTourist().getId());
            if (showTravellerContact && booking.getStatus() == BookingStatus.CONFIRMED) {
                body.put("touristEmail", booking.getTourist().getEmail());
            }
        }
        body.put("assignmentStatus", booking.getAssignmentStatus() == null ? null : booking.getAssignmentStatus().name());
        splits.findFirstByBookingIdOrderByVersionDesc(booking.getId()).ifPresent(split -> {
            Map<String, Object> view = new LinkedHashMap<>();
            view.put("currency", split.getCurrency());
            view.put("guideAmount", split.getGuideAmount());
            view.put("status", split.getStatus().name());
            if (agencyTotals) {
                view.put("agencyAmount", split.getAgencyAmount());
                view.put("grossAmount", split.getGrossAmount());
                view.put("platformFeeAmount", split.getPlatformFeeAmount());
            }
            body.put("split", view);
        });
        return body;
    }

    private Map<String, Object> block(AvailabilityBlock block) {
        Map<String, Object> row = new LinkedHashMap<>();
        row.put("id", block.getId());
        row.put("startDate", block.getStartDate());
        row.put("endDate", block.getEndDate());
        row.put("startTime", block.getStartTime());
        row.put("endTime", block.getEndTime());
        row.put("type", block.getType().name());
        row.put("note", block.getNote());
        return row;
    }
}
