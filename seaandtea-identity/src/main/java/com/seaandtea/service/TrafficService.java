package com.seaandtea.service;

import com.seaandtea.dto.TrafficLiveResponse;
import com.seaandtea.dto.TrafficPagesResponse;
import com.seaandtea.dto.TrafficPresenceRequest;
import com.seaandtea.dto.TrafficViewRequest;
import com.seaandtea.entity.Guide;
import com.seaandtea.entity.PageViewDaily;
import com.seaandtea.entity.Tour;
import com.seaandtea.entity.TrafficPresence;
import com.seaandtea.entity.User;
import com.seaandtea.entity.NewsPost;
import com.seaandtea.repository.GuideRepository;
import com.seaandtea.repository.NewsPostRepository;
import com.seaandtea.repository.PageViewDailyRepository;
import com.seaandtea.repository.TourRepository;
import com.seaandtea.repository.TrafficPresenceRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.net.Inet4Address;
import java.net.InetAddress;
import java.net.URLDecoder;
import java.net.UnknownHostException;
import java.nio.charset.StandardCharsets;
import java.util.regex.Pattern;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class TrafficService {

    static final String UNKNOWN = "Unknown";

    private static final Pattern IPV4 = Pattern.compile(
            "^(?:25[0-5]|2[0-4]\\d|1\\d\\d|[1-9]\\d|\\d)(?:\\.(?:25[0-5]|2[0-4]\\d|1\\d\\d|[1-9]\\d|\\d)){3}$");

    private final PageViewDailyRepository pageViews;
    private final TrafficPresenceRepository presence;
    private final TourRepository tours;
    private final GuideRepository guides;
    private final NewsPostRepository articles;

    @Transactional
    public void recordView(TrafficViewRequest request, String countryHeader) {
        requireVisitorKey(request.getVisitorKey());
        String pageType = requirePageType(request.getPageType());
        Long pageId = requirePageId(pageType, request.getPageId());
        String country = countryCode(countryHeader);
        LocalDate today = LocalDate.now();
        PageViewDaily row = pageViews
                .findByPageTypeAndPageIdAndViewDateAndCountryCode(pageType, pageId, today, country)
                .orElseGet(() -> pageViews.save(PageViewDaily.builder()
                        .pageType(pageType)
                        .pageId(pageId)
                        .viewDate(today)
                        .countryCode(country)
                        .viewCount(0L)
                        .build()));
        row.setViewCount(row.getViewCount() + 1L);
    }

    @Transactional
    public void recordPresence(TrafficPresenceRequest request, String countryHeader, String cityHeader, String ipAddress) {
        String visitorKey = requireVisitorKey(request.getVisitorKey());
        String path = cleanPath(request.getPath());
        PageTarget target = optionalPage(request.getPageType(), request.getPageId());
        TrafficPresence row = new TrafficPresence();
        row.setVisitorKey(visitorKey);
        row.setPath(path);
        row.setPageType(target == null ? null : target.type());
        row.setPageId(target == null ? null : target.id());
        row.setCountryCode(blankToNull(countryCode(countryHeader)));
        row.setCity(blankToNull(city(cityHeader)));
        row.setIpAddress(blankToNull(ipAddress));
        row.setLastSeen(LocalDateTime.now());
        presence.save(row);
    }

    @Transactional
    public TrafficLiveResponse live() {
        LocalDateTime now = LocalDateTime.now();
        presence.deleteByLastSeenBefore(now.minusMinutes(15));
        List<TrafficPresence> rows = presence.findByLastSeenAfter(now.minusMinutes(2));
        rows.sort(Comparator.comparing(TrafficPresence::getLastSeen).reversed());

        Map<Long, String> tourTitles = tourTitles(rows.stream()
                .filter(row -> "TOUR".equals(row.getPageType()) && row.getPageId() != null)
                .map(TrafficPresence::getPageId)
                .collect(Collectors.toSet()));
        Map<Long, String> guideNames = guideNames(rows.stream()
                .filter(row -> "GUIDE".equals(row.getPageType()) && row.getPageId() != null)
                .map(TrafficPresence::getPageId)
                .collect(Collectors.toSet()));
        Map<Long, String> articleTitles = articleTitles(rows.stream()
                .filter(row -> "ARTICLE".equals(row.getPageType()) && row.getPageId() != null)
                .map(TrafficPresence::getPageId)
                .collect(Collectors.toSet()));

        List<TrafficLiveResponse.Visitor> visitors = new ArrayList<>();
        Map<String, Long> byCountry = new LinkedHashMap<>();
        Map<String, IpTally> byIp = new LinkedHashMap<>();
        for (TrafficPresence row : rows) {
            String country = countryLabel(row.getCountryCode());
            String cityName = row.getCity() == null ? "" : row.getCity();
            String ip = row.getIpAddress() == null ? "" : row.getIpAddress();
            byCountry.merge(country, 1L, Long::sum);
            if (!ip.isBlank()) {
                IpTally tally = byIp.computeIfAbsent(ip, key -> new IpTally());
                if (tally.visitors == 0) {
                    tally.country = country;
                    tally.city = cityName;
                }
                tally.visitors++;
            }
            visitors.add(TrafficLiveResponse.Visitor.builder()
                    .path(row.getPath())
                    .pageType(row.getPageType())
                    .pageId(row.getPageId())
                    .title(titleFor(row.getPageType(), row.getPageId(), row.getPath(), tourTitles, guideNames, articleTitles))
                    .country(country)
                    .city(cityName)
                    .ip(ip)
                    .lastSeen(row.getLastSeen().atZone(ZoneId.systemDefault()).toOffsetDateTime().toString())
                    .build());
        }

        List<TrafficLiveResponse.CountryCount> countries = byCountry.entrySet().stream()
                .map(entry -> TrafficLiveResponse.CountryCount.builder()
                        .country(entry.getKey())
                        .visitors(entry.getValue())
                        .build())
                .sorted(Comparator.comparingLong(TrafficLiveResponse.CountryCount::getVisitors).reversed()
                        .thenComparing(TrafficLiveResponse.CountryCount::getCountry))
                .toList();

        List<TrafficLiveResponse.IpCount> ips = byIp.entrySet().stream()
                .map(entry -> TrafficLiveResponse.IpCount.builder()
                        .ip(entry.getKey())
                        .visitors(entry.getValue().visitors)
                        .country(entry.getValue().country)
                        .city(entry.getValue().city)
                        .build())
                .sorted(Comparator.comparingLong(TrafficLiveResponse.IpCount::getVisitors).reversed()
                        .thenComparing(TrafficLiveResponse.IpCount::getIp))
                .toList();

        return TrafficLiveResponse.builder()
                .activeVisitors(visitors.size())
                .visitors(visitors)
                .countries(countries)
                .ips(ips)
                .build();
    }

    @Transactional(readOnly = true)
    public TrafficPagesResponse pages(String range) {
        String normalized = normalizeRange(range);
        boolean all = "all".equals(normalized);
        LocalDate today = LocalDate.now();
        LocalDate windowStart = "30d".equals(normalized) ? today.minusDays(29) : today.minusDays(6);
        int buckets = "30d".equals(normalized) ? 30 : 7;
        List<PageViewDaily> rows = all
                ? pageViews.findAll()
                : pageViews.findByViewDateGreaterThanEqual(windowStart);
        if (all) {
            LocalDate earliest = rows.stream()
                    .map(PageViewDaily::getViewDate)
                    .filter(date -> date != null)
                    .min(Comparator.naturalOrder())
                    .orElse(today);
            long span = Math.max(1, ChronoUnit.DAYS.between(earliest, today) + 1);
            buckets = (int) Math.min(14, span);
            windowStart = earliest;
        }
        List<PageViewDaily> previousRows = all
                ? List.of()
                : pageViews.findByViewDateGreaterThanEqualAndViewDateLessThan(windowStart.minusDays(buckets), windowStart);

        Map<Long, List<PageViewDaily>> homeRows = new LinkedHashMap<>();
        Map<Long, List<PageViewDaily>> articleRows = new LinkedHashMap<>();
        Map<Long, List<PageViewDaily>> tourRows = new LinkedHashMap<>();
        Map<Long, List<PageViewDaily>> guideRows = new LinkedHashMap<>();
        long homeViews = 0;
        long articleViews = 0;
        long tourViews = 0;
        long guideViews = 0;
        for (PageViewDaily row : rows) {
            if ("HOME".equals(row.getPageType())) {
                homeRows.computeIfAbsent(row.getPageId(), id -> new ArrayList<>()).add(row);
                homeViews += row.getViewCount();
            } else if ("ARTICLE".equals(row.getPageType())) {
                articleRows.computeIfAbsent(row.getPageId(), id -> new ArrayList<>()).add(row);
                articleViews += row.getViewCount();
            } else if ("TOUR".equals(row.getPageType())) {
                tourRows.computeIfAbsent(row.getPageId(), id -> new ArrayList<>()).add(row);
                tourViews += row.getViewCount();
            } else if ("GUIDE".equals(row.getPageType())) {
                guideRows.computeIfAbsent(row.getPageId(), id -> new ArrayList<>()).add(row);
                guideViews += row.getViewCount();
            }
        }

        Map<Long, String> tourTitles = tourTitles(tourRows.keySet());
        Map<Long, String> guideNames = guideNames(guideRows.keySet());
        Map<Long, String> articleTitles = articleTitles(articleRows.keySet());
        List<TrafficPagesResponse.PageViews> homePages = pageList(homeRows, Map.of(1L, "Home"), "Home", windowStart, today, buckets);

        return TrafficPagesResponse.builder()
                .range(normalized)
                .homeViews(homeViews)
                .homeCountries(homePages.isEmpty() ? List.of() : homePages.get(0).getCountries())
                .articleViews(articleViews)
                .tourViews(tourViews)
                .guideViews(guideViews)
                .homeSeries(seriesBuckets(rows, "HOME", windowStart, today, buckets))
                .articleSeries(seriesBuckets(rows, "ARTICLE", windowStart, today, buckets))
                .tourSeries(seriesBuckets(rows, "TOUR", windowStart, today, buckets))
                .guideSeries(seriesBuckets(rows, "GUIDE", windowStart, today, buckets))
                .previousHomeViews(all ? null : total(previousRows, "HOME"))
                .previousArticleViews(all ? null : total(previousRows, "ARTICLE"))
                .previousTourViews(all ? null : total(previousRows, "TOUR"))
                .previousGuideViews(all ? null : total(previousRows, "GUIDE"))
                .articles(pageList(articleRows, articleTitles, "Article", windowStart, today, buckets))
                .tours(pageList(tourRows, tourTitles, "Tour", windowStart, today, buckets))
                .guides(pageList(guideRows, guideNames, "Guide", windowStart, today, buckets))
                .build();
    }

    private List<TrafficPagesResponse.PageViews> pageList(
            Map<Long, List<PageViewDaily>> grouped,
            Map<Long, String> titles,
            String fallback,
            LocalDate seriesStart,
            LocalDate seriesEnd,
            int buckets) {
        return grouped.entrySet().stream()
                .map(entry -> {
                    long total = entry.getValue().stream().mapToLong(PageViewDaily::getViewCount).sum();
                    List<TrafficPagesResponse.CountryViews> countries = entry.getValue().stream()
                            .collect(Collectors.groupingBy(row -> countryLabel(row.getCountryCode()), Collectors.summingLong(PageViewDaily::getViewCount)))
                            .entrySet().stream()
                            .map(country -> TrafficPagesResponse.CountryViews.builder()
                                    .country(country.getKey())
                                    .views(country.getValue())
                                    .build())
                            .sorted(Comparator.comparingLong(TrafficPagesResponse.CountryViews::getViews).reversed()
                                    .thenComparing(TrafficPagesResponse.CountryViews::getCountry))
                            .toList();
                    String title = titles.get(entry.getKey());
                    return TrafficPagesResponse.PageViews.builder()
                            .pageId(entry.getKey())
                            .title(title == null || title.isBlank() ? fallback + " " + entry.getKey() : title)
                            .views(total)
                            .countries(countries)
                            .series(seriesBuckets(entry.getValue(), null, seriesStart, seriesEnd, buckets))
                            .build();
                })
                .sorted(Comparator.comparingLong(TrafficPagesResponse.PageViews::getViews).reversed()
                        .thenComparing(TrafficPagesResponse.PageViews::getTitle))
                .toList();
    }

    private Map<Long, String> articleTitles(java.util.Collection<Long> ids) {
        if (ids == null || ids.isEmpty()) {
            return Map.of();
        }
        Map<Long, String> titles = new LinkedHashMap<>();
        for (NewsPost post : articles.findAllById(ids)) {
            titles.put(post.getId(), post.getTitle());
        }
        return titles;
    }

    private Map<Long, String> tourTitles(java.util.Collection<Long> ids) {
        if (ids == null || ids.isEmpty()) {
            return Map.of();
        }
        Map<Long, String> titles = new LinkedHashMap<>();
        for (Tour tour : tours.findAllById(ids)) {
            titles.put(tour.getId(), tour.getTitle());
        }
        return titles;
    }

    private Map<Long, String> guideNames(java.util.Collection<Long> ids) {
        if (ids == null || ids.isEmpty()) {
            return Map.of();
        }
        Map<Long, String> names = new LinkedHashMap<>();
        for (Guide guide : guides.findWithUserByIdIn(ids)) {
            names.put(guide.getId(), displayName(guide.getUser()));
        }
        return names;
    }

    private static String displayName(User user) {
        if (user == null) {
            return "";
        }
        String first = user.getFirstName() == null ? "" : user.getFirstName().trim();
        String last = user.getLastName() == null ? "" : user.getLastName().trim();
        return (first + " " + last).trim();
    }

    private static String titleFor(
            String pageType,
            Long pageId,
            String path,
            Map<Long, String> tourTitles,
            Map<Long, String> guideNames,
            Map<Long, String> articleTitles) {
        if ("HOME".equals(pageType)) {
            return "Home";
        }
        if ("ARTICLE".equals(pageType) && pageId != null) {
            String title = articleTitles.get(pageId);
            return title == null || title.isBlank() ? "Article " + pageId : title;
        }
        if ("TOUR".equals(pageType) && pageId != null) {
            String title = tourTitles.get(pageId);
            return title == null || title.isBlank() ? "Tour " + pageId : title;
        }
        if ("GUIDE".equals(pageType) && pageId != null) {
            String name = guideNames.get(pageId);
            return name == null || name.isBlank() ? "Guide " + pageId : name;
        }
        return path;
    }

    private static List<Long> seriesBuckets(
            List<PageViewDaily> rows, String pageType, LocalDate start, LocalDate end, int bucketCount) {
        int size = Math.max(bucketCount, 1);
        long span = Math.max(1, ChronoUnit.DAYS.between(start, end) + 1);
        long[] buckets = new long[size];
        for (PageViewDaily row : rows) {
            if (pageType != null && !pageType.equals(row.getPageType())) {
                continue;
            }
            LocalDate date = row.getViewDate();
            if (date == null || date.isBefore(start) || date.isAfter(end)) {
                continue;
            }
            int index = (int) (ChronoUnit.DAYS.between(start, date) * size / span);
            if (index >= size) {
                index = size - 1;
            }
            if (index < 0) {
                continue;
            }
            buckets[index] += row.getViewCount();
        }
        List<Long> series = new ArrayList<>(size);
        for (long bucket : buckets) {
            series.add(bucket);
        }
        return series;
    }

    private static long total(List<PageViewDaily> rows, String pageType) {
        return rows.stream()
                .filter(row -> pageType.equals(row.getPageType()))
                .mapToLong(PageViewDaily::getViewCount)
                .sum();
    }

    static String normalizeRange(String range) {
        if (range == null || range.isBlank() || "7d".equals(range)) {
            return "7d";
        }
        if ("30d".equals(range) || "all".equals(range)) {
            return range;
        }
        throw new IllegalArgumentException("range must be 7d, 30d, or all");
    }

    static String countryCode(String header) {
        if (header == null) {
            return "";
        }
        String value = header.trim().toUpperCase(Locale.ROOT);
        if (value.length() == 2 && Character.isLetter(value.charAt(0)) && Character.isLetter(value.charAt(1))) {
            return value;
        }
        return "";
    }

    static String countryLabel(String code) {
        return code == null || code.isBlank() ? UNKNOWN : code;
    }

    public static String clientIp(String vercelForwardedFor, String realIp, String forwardedFor, String remoteAddr) {
        for (String candidate : new String[] {
                firstHop(vercelForwardedFor),
                firstHop(realIp),
                firstHop(forwardedFor),
                firstHop(remoteAddr)
        }) {
            String ip = sanitizeIp(candidate);
            if (ip != null) {
                return ip;
            }
        }
        return null;
    }

    static String sanitizeIp(String raw) {
        if (raw == null) {
            return null;
        }
        String value = raw.trim();
        if (value.isEmpty() || "unknown".equalsIgnoreCase(value)) {
            return null;
        }
        if (value.charAt(0) == '[') {
            int end = value.indexOf(']');
            if (end <= 1) {
                return null;
            }
            value = value.substring(1, end);
        } else {
            int colon = value.indexOf(':');
            int lastColon = value.lastIndexOf(':');
            if (colon > 0 && colon == lastColon && value.indexOf('.') > 0) {
                String port = value.substring(colon + 1);
                if (!port.isEmpty() && port.chars().allMatch(Character::isDigit)) {
                    value = value.substring(0, colon);
                }
            }
        }
        int zone = value.indexOf('%');
        if (zone >= 0) {
            value = value.substring(0, zone);
        }
        value = value.trim();
        if (value.isEmpty() || value.length() > 45 || !looksLikeIp(value)) {
            return null;
        }
        try {
            InetAddress address = InetAddress.getByName(value);
            if (address instanceof Inet4Address) {
                return address.getHostAddress();
            }
            String host = address.getHostAddress();
            int zoneId = host.indexOf('%');
            if (zoneId >= 0) {
                host = host.substring(0, zoneId);
            }
            return host.toLowerCase(Locale.ROOT);
        } catch (UnknownHostException ex) {
            return null;
        }
    }

    private static String firstHop(String value) {
        if (value == null) {
            return null;
        }
        int comma = value.indexOf(',');
        return (comma >= 0 ? value.substring(0, comma) : value).trim();
    }

    private static boolean looksLikeIp(String value) {
        if (IPV4.matcher(value).matches()) {
            return true;
        }
        int colons = 0;
        for (int i = 0; i < value.length(); i++) {
            char character = value.charAt(i);
            if (character == ':') {
                colons++;
            } else if (character != '.' && Character.digit(character, 16) < 0) {
                return false;
            }
        }
        return colons >= 2 && colons <= 7;
    }

    static String city(String header) {
        if (header == null || header.isBlank()) {
            return "";
        }
        String decoded;
        try {
            decoded = URLDecoder.decode(header.trim(), StandardCharsets.UTF_8);
        } catch (IllegalArgumentException ex) {
            decoded = header.trim();
        }
        decoded = decoded.replaceAll("\\p{Cntrl}", "").trim();
        if (decoded.length() > 120) {
            decoded = decoded.substring(0, 120);
        }
        return decoded;
    }

    private static String requireVisitorKey(String visitorKey) {
        if (visitorKey == null || visitorKey.isBlank()) {
            throw new IllegalArgumentException("visitorKey must be a UUID");
        }
        try {
            return UUID.fromString(visitorKey.trim()).toString();
        } catch (IllegalArgumentException ex) {
            throw new IllegalArgumentException("visitorKey must be a UUID");
        }
    }

    private static String requirePageType(String pageType) {
        if (pageType == null) {
            throw new IllegalArgumentException("pageType must be HOME, ARTICLE, TOUR, or GUIDE");
        }
        String value = pageType.trim().toUpperCase(Locale.ROOT);
        if (!"HOME".equals(value) && !"ARTICLE".equals(value) && !"TOUR".equals(value) && !"GUIDE".equals(value)) {
            throw new IllegalArgumentException("pageType must be HOME, ARTICLE, TOUR, or GUIDE");
        }
        return value;
    }

    private static Long requirePageId(String pageType, Long pageId) {
        if ("HOME".equals(pageType)) {
            if (pageId == null || pageId != 1L) {
                throw new IllegalArgumentException("pageId must be 1 for the home page");
            }
            return 1L;
        }
        if (pageId == null || pageId < 1) {
            throw new IllegalArgumentException("pageId must be a positive number");
        }
        return pageId;
    }

    private static PageTarget optionalPage(String pageType, Long pageId) {
        boolean typeBlank = pageType == null || pageType.isBlank();
        boolean idBlank = pageId == null;
        if (typeBlank && idBlank) {
            return null;
        }
        if (typeBlank || idBlank) {
            throw new IllegalArgumentException("pageType and pageId must be sent together");
        }
        String type = requirePageType(pageType);
        return new PageTarget(type, requirePageId(type, pageId));
    }

    static String cleanPath(String path) {
        if (path == null || path.isBlank()) {
            throw new IllegalArgumentException("path is required");
        }
        String value = path.trim();
        int query = value.indexOf('?');
        if (query >= 0) {
            value = value.substring(0, query);
        }
        int hash = value.indexOf('#');
        if (hash >= 0) {
            value = value.substring(0, hash);
        }
        if (!value.startsWith("/")
                || value.startsWith("//")
                || value.contains("..")
                || value.startsWith("/admin")
                || value.chars().anyMatch(Character::isISOControl)) {
            throw new IllegalArgumentException("path is invalid");
        }
        if (value.length() > 300) {
            value = value.substring(0, 300);
        }
        return value;
    }

    private static String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value;
    }

    private record PageTarget(String type, Long id) {
    }

    private static final class IpTally {
        private long visitors;
        private String country = "";
        private String city = "";
    }
}
