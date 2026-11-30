package com.back.event.service;

import com.back.event.dto.*;
import com.back.event.exception.EventException;
import com.back.event.mapper.EventMapper;
import com.back.global.security.AuthUtils;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.YearMonth; // 날짜 계산을 위해 필요
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

@Slf4j
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class EventServiceImpl implements EventService {

    private final EventMapper eventMapper;

    @Override
    public EventPageResponse getEventsByPeriod(String from, String to) {
        // 2026-03로 와도 날짜를 특정해서 와도 처리 가능하도록
        // 7자리(2026-03)로 오면 10자리(2026-03-01 / 2026-03-31)로 변환
        String formattedFrom = formatToStartDate(from);
        String formattedTo = formatToEndDate(to);

        log.info("조회 기간 변환: {} ~ {} -> {} ~ {}", from, to, formattedFrom, formattedTo);

        List<EventDataResponse> events = eventMapper.findEventsByPeriod(formattedFrom, formattedTo, viewerSeesAlumni());
        attachImages(events);
        return new EventPageResponse("일정 목록을 성공적으로 불러왔습니다.", events);
    }

    @Override
    public EventResponse getEventById(Long eventId) {
        // 동문회 전용 일정은 볼 수 없는 사람에게 없는 일정과 똑같이 404 (있다는 것도 알리지 않는다)
        EventDataResponse event = eventMapper.findEventById(eventId, viewerSeesAlumni());
        if (event == null) {
            throw new EventException("해당 일정을 찾을 수 없습니다.", HttpStatus.NOT_FOUND);
        }
        attachImages(List.of(event));
        return new EventResponse("일정 상세 정보를 성공적으로 불러왔습니다.", event);
    }

    /**
     * 지금 요청한 사람이 동문회 전용 일정을 볼 수 있는가 — 로그인한 동문회 회원과 관리자.
     * 일정 API 는 비로그인 공개 경로라 토큰이 있으면 필터가 인증을 심고, 없으면 익명이다.
     */
    private static boolean viewerSeesAlumni() {
        return EventAudience.canSeeAlumni(AuthUtils.memberType(), AuthUtils.adminLevel());
    }

    /** 일정들의 이미지를 한 번의 쿼리로 받아 각 일정에 붙인다 (없으면 빈 목록 그대로) */
    private void attachImages(List<EventDataResponse> events) {
        if (events == null || events.isEmpty()) {
            return;
        }
        List<Long> ids = events.stream().map(EventDataResponse::getEventId).toList();
        Map<Long, List<EventImageResponse>> byEvent = eventMapper.findImagesByEventIds(ids).stream()
                .collect(Collectors.groupingBy(EventImageRow::getEventId,
                        Collectors.mapping(EventServiceImpl::toImageResponse, Collectors.toList())));
        events.forEach(e -> e.setImages(byEvent.getOrDefault(e.getEventId(), List.of())));
    }

    public static EventImageResponse toImageResponse(EventImageRow row) {
        return new EventImageResponse(row.getImageId(), "/api/event/images/" + row.getImageId(), row.getFileName());
    }

    @Override
    public EventImageRow getImageForDownload(Long imageId) {
        EventImageRow row = eventMapper.findImageRow(imageId);
        // 없는 이미지 · 지운 이미지 · 지운 일정의 이미지는 전부 404 로 통일 (존재 여부를 알리지 않는다)
        // 동문회 전용 일정의 이미지도 볼 수 없는 사람에게는 같은 404 — 화면은 로그인 토큰을 실어 받아 간다(AuthedImage)
        if (row == null || !"normal".equals(row.getState()) || !"normal".equals(row.getEventState())
                || !EventAudience.isVisible(row.getEventAudience(), AuthUtils.memberType(), AuthUtils.adminLevel())) {
            throw new EventException("존재하지 않는 이미지입니다.", HttpStatus.NOT_FOUND);
        }
        return row;
    }

    @Override
    public List<EventCategoryResponse> getEventCategories() {
        return eventMapper.findActiveEventCategories();
    }

    /**
     * 구글 캘린더 "URL로 추가" 구독용 iCalendar(ICS) 피드.
     *
     * 프론트의 [구독하기] 버튼은 이 피드 주소를
     * https://calendar.google.com/calendar/render?cid={URL인코딩한 피드 주소}
     * 로 여는 것이 전부다. 구글이 주기적으로(수 시간~하루) 이 URL을 다시 읽어가므로
     * 이후 등록/수정/삭제되는 일정이 구독자 캘린더에 자동 반영된다.
     * 구글 서버가 인증 없이 가져가야 하므로 이 피드는 PUBLIC 이다.
     */
    @Override
    public String buildCalendarFeed() {
        return buildIcs(eventMapper.findAllForCalendar(), "필사그래피 일정");
    }

    /**
     * 회원 전용 구독 피드. 공개 피드와 같은 규칙(UID·종일·이스케이프)으로 만들되, 동문회 전용까지 읽어 와서
     * includeAudience 가 받기로 한 대상만 넣는다. 구독 앱은 피드를 통째로 다시 읽으므로 빠진 일정은 앱에서도 사라진다.
     */
    @Override
    public String buildCalendarFeed(java.util.function.Predicate<String> includeAudience, String calendarName) {
        List<EventCalendarRow> rows = eventMapper.findAllForCalendarIncludingAlumni().stream()
                .filter(row -> includeAudience.test(row.getAudience()))
                .toList();
        return buildIcs(rows, calendarName);
    }

    /**
     * 일정 1건짜리 ICS.
     *
     * 안드로이드는 구독(URL) 경로가 없다 — 구글 캘린더 앱에 "URL로 추가"가 없고 webcal:// 을 받는 앱도 없다.
     * 그래서 전체 구독 대신 "이 일정만 담기"로 대신한다. 받은 쪽에서는 구독이 아니라 가져오기(import)라
     * 이후 수정은 반영되지 않는다 — 전체 구독(calendar.ics)과 용도가 다르다.
     */
    @Override
    public String buildEventFeed(Long eventId) {
        return buildEventFeed(eventId, viewerSeesAlumni());
    }

    /**
     * 연동 캘린더(네이버)에 넣을 ICS — 받는 사람 판정은 호출한 쪽(연동 대상 고르기)이 이미 했으므로
     * 요청자 기준 공개 판정 없이 만든다. 비동기 스레드라 요청자도 없다.
     */
    @Override
    public String buildEventFeedForSync(Long eventId) {
        return buildEventFeed(eventId, true);
    }

    private String buildEventFeed(Long eventId, boolean includeAlumni) {
        EventCalendarRow row = eventMapper.findOneForCalendar(eventId, includeAlumni);
        if (row == null) {
            throw new EventException("존재하지 않거나 삭제된 일정입니다.", HttpStatus.NOT_FOUND);
        }
        return buildIcs(List.of(row), "필사그래피 일정");
    }

    // VCALENDAR 헤더 + VEVENT 들 + 푸터.
    // 전체 피드와 단일 일정이 같은 규칙(UID·종일 처리·이스케이프)을 쓰도록 한곳에 모아 둔다.
    private String buildIcs(List<EventCalendarRow> rows, String calendarName) {
        StringBuilder sb = new StringBuilder();
        line(sb, "BEGIN:VCALENDAR");
        line(sb, "VERSION:2.0");
        line(sb, "PRODID:-//pilsagraphy//homepage//KO");
        line(sb, "CALSCALE:GREGORIAN");
        line(sb, "METHOD:PUBLISH");
        line(sb, "X-WR-CALNAME:" + escapeIcs(calendarName));
        line(sb, "X-WR-TIMEZONE:Asia/Seoul");

        for (EventCalendarRow row : rows) {
            line(sb, "BEGIN:VEVENT");
            // UID 는 일정마다 고정 — 같은 UID 로 다시 내려가면 구글이 "수정"으로 인식한다
            line(sb, "UID:pilsa-event-" + row.getEventId() + "@pilsagraphy");
            line(sb, "DTSTAMP:" + row.getDtstamp());
            if (Boolean.FALSE.equals(row.getAllDay())) {
                // 시각이 있는 일정. UTC(Z)로 적는다 — TZID 를 쓰려면 VTIMEZONE 정의가 따라야 하는데
                // 그것 없이 TZID 만 보내면 일부 캘린더 앱이 시각을 어긋나게 읽는다
                line(sb, "DTSTART:" + row.getStartUtc());
                line(sb, "DTEND:" + row.getEndUtc());
            } else {
                // 시각 없는 종일 일정. DTEND 는 배타적이라 SQL 에서 종료일 + 1일로 만들어 온다
                line(sb, "DTSTART;VALUE=DATE:" + row.getStartDate());
                line(sb, "DTEND;VALUE=DATE:" + row.getEndDateExclusive());
            }
            line(sb, "SUMMARY:" + escapeIcs(row.getTitle()));
            if (row.getCategory() != null && !row.getCategory().isBlank()) {
                line(sb, "CATEGORIES:" + escapeIcs(row.getCategory()));
            }
            if (row.getDescription() != null && !row.getDescription().isBlank()) {
                // 마크다운 기호를 걷어낸 평문으로 (세부 사항은 편집기가 마크다운으로 저장한다)
                line(sb, "DESCRIPTION:" + escapeIcs(com.back.global.util.MarkdownText.toPlain(row.getDescription())));
            }
            line(sb, "END:VEVENT");
        }
        line(sb, "END:VCALENDAR");
        return sb.toString();
    }

    // RFC 5545 이스케이프: 백슬래시·쉼표·세미콜론·개행
    private String escapeIcs(String value) {
        return value.replace("\\", "\\\\")
                .replace(";", "\\;")
                .replace(",", "\\,")
                .replace("\r\n", "\\n")
                .replace("\n", "\\n");
    }

    // 한 줄 기록 + 75옥텟 초과 시 접기(folding). UTF-8 문자 중간이 잘리지 않게 문자 단위로 누적한다
    private void line(StringBuilder sb, String content) {
        int octets = 0;
        for (int i = 0; i < content.length(); ) {
            int cp = content.codePointAt(i);
            int size = new String(Character.toChars(cp)).getBytes(java.nio.charset.StandardCharsets.UTF_8).length;
            if (octets + size > 70) { // 이어지는 줄은 공백 1칸으로 시작 (RFC 5545 §3.1)
                sb.append("\r\n ");
                octets = 1;
            }
            sb.appendCodePoint(cp);
            octets += size;
            i += Character.charCount(cp);
        }
        sb.append("\r\n");
    }

    // 시작일 변환: 2026-03 -> 2026-03-01
    private String formatToStartDate(String date) {
        if (date.length() == 7) return date + "-01";
        return date;
    }

    // 종료일 변환: 2026-03 -> 2026-03-31 (해당 월의 실제 마지막 날 계산)
    private String formatToEndDate(String date) {
        if (date.length() == 7) {
            YearMonth yearMonth = YearMonth.parse(date);
            return date + "-" + yearMonth.lengthOfMonth(); // 28, 30, 31일을 정확히 계산
        }
        return date;
    }
    }