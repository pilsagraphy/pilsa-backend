package com.back.mypage.calendar.service;

import com.back.global.oauth.GoogleIntegrationException;
import com.back.mypage.calendar.dto.CalendarLinkScope;
import com.back.mypage.calendar.dto.IcsFeedLink;
import com.back.mypage.calendar.mapper.IcsFeedMapper;
import com.back.event.service.EventService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.security.SecureRandom;
import java.time.format.DateTimeFormatter;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 회원 전용 구독 주소 — 아이폰·맥 캘린더 '구독' (PM 2026-11-30).
 *
 * 주소: /api/event/feed/{token}.ics — token 은 32바이트 난수(base64url 43자)라 추측할 수 없고, 그 주소가 곧 열람 권한이다.
 * 공개 주소와 같은 ICS 를 만들되 token 주인의 신분·받기 스위치로 거른다(구글·카카오 연동과 같은 CalendarLinkScope 규칙).
 * 신분은 매번 다시 읽으므로 졸업해도 주소는 그대로 맞게 바뀐다. 해제하면 행을 지워 옛 주소는 404 가 된다.
 *
 * 구글 서버에 넣는 연동과 달리 서버가 캘린더에 직접 쓰지 않는다 — 구독 앱이 몇 시간마다 이 주소를 다시 읽어 간다.
 * 그래서 스위치를 끄면 다음 갱신 때 그쪽 일정이 앱에서 저절로 빠진다(지울지 따로 묻지 않는다).
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class IcsFeedService {

    public static final String PROVIDER = "ics";
    private static final DateTimeFormatter FORMATTER = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");
    private static final SecureRandom RANDOM = new SecureRandom();

    private final IcsFeedMapper mapper;
    private final EventService eventService;

    public static String feedPath(String token) {
        return "/api/event/feed/" + token + ".ics";
    }

    public Map<String, Object> getStatus(Long userId) {
        return toStatus(mapper.findByUserId(userId));
    }

    /**
     * 전용 주소 만들기 — 이미 있으면 그 주소를 그대로 주고 받기 스위치만 고른 값으로 맞춘다(같은 기기에서 다시 눌러도 주소가 바뀌지 않게).
     * student/alumni 를 안 보내면 신분 기본값(재학생=재학생 일정, 동문회=동문회 일정만).
     */
    @Transactional
    public Map<String, Object> create(Long userId, Boolean student, Boolean alumni, String memberType, boolean canChooseAlumni) {
        boolean[] scopes = resolveScopes(student, alumni, memberType, canChooseAlumni);
        IcsFeedLink existing = mapper.findByUserId(userId);
        if (existing == null) {
            mapper.insert(userId, newToken(), scopes[0], scopes[1]);
            log.info("전용 구독 주소 생성 - userId={}", userId);
        } else if (student != null || alumni != null) {
            mapper.updateScopes(userId, scopes[0], scopes[1]);
        }
        return toStatus(mapper.findByUserId(userId));
    }

    /** 구독 해제 — 옛 주소는 곧바로 404 (구독 앱에서는 다음 갱신 때 일정이 사라지거나 오류로 보인다) */
    @Transactional
    public void delete(Long userId) {
        if (mapper.deleteByUserId(userId) == 0) {
            throw new GoogleIntegrationException("만든 구독 주소가 없습니다.", HttpStatus.NOT_FOUND);
        }
        log.info("전용 구독 주소 해제 - userId={}", userId);
    }

    /** 구독 앱이 가져가는 피드. 없는(해제한·탈퇴한) 주소면 null */
    public String buildFeed(String token) {
        if (token == null || !token.matches("[A-Za-z0-9_-]{20,64}")) {
            return null;
        }
        IcsFeedLink link = mapper.findByToken(token);
        if (link == null) {
            return null;
        }
        mapper.touchFetched(link.getUserId());
        return eventService.buildCalendarFeed(link::wants, "필사그래피 일정");
    }

    private static boolean[] resolveScopes(Boolean student, Boolean alumni, String memberType, boolean canChooseAlumni) {
        if (student == null && alumni == null) {
            return CalendarLinkScope.defaultsFor(memberType);
        }
        boolean a = Boolean.TRUE.equals(alumni) && canChooseAlumni;
        boolean s = Boolean.TRUE.equals(student) || !canChooseAlumni;
        if (!s && !a) {
            return CalendarLinkScope.defaultsFor(memberType);
        }
        return new boolean[]{s, a};
    }

    private static String newToken() {
        byte[] bytes = new byte[32];
        RANDOM.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }

    private static Map<String, Object> toStatus(IcsFeedLink link) {
        Map<String, Object> status = new LinkedHashMap<>();
        status.put("linked", link != null);
        status.put("feedPath", link == null ? null : feedPath(link.getToken()));
        status.put("syncStudent", link != null && link.studentOn());
        status.put("syncAlumni", link != null && link.alumniOn());
        status.put("lastFetchedAt", link == null || link.getLastFetchedAt() == null ? null : link.getLastFetchedAt().format(FORMATTER));
        return status;
    }
}
