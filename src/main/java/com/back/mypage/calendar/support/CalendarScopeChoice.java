package com.back.mypage.calendar.support;

import lombok.RequiredArgsConstructor;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;

import java.util.concurrent.TimeUnit;

/**
 * 연동을 시작할 때 고른 "재학생 일정 / 동문회 일정" 을 동의 화면 왕복 동안 들고 있는다.
 *
 * 동의 URL 발급(authorize) 때 고른 값을 넣어 두고, 콜백(completeLink)이 꺼내 연동 행에 적는다.
 * OAuth state 에 싣지 않는 이유: state 형식은 로그인·계정 연결과 같이 쓰는 것이라 캘린더 때문에 바꾸지 않는다.
 * 같은 사람·같은 서비스는 한 번에 하나만 진행하므로 (제공자, 회원) 키 하나면 충분하다. 수명은 state 보다 길게 10분.
 */
@Component
@RequiredArgsConstructor
public class CalendarScopeChoice {

    private static final String KEY_PREFIX = "calendar:scope-choice:";
    private static final long TTL_MINUTES = 10;

    private final StringRedisTemplate redisTemplate;

    /** 고른 값 저장. 둘 다 null 이면(옛 화면) 지난 값도 지운다 — 콜백이 기본값을 쓰게 */
    public void remember(String provider, Long userId, Boolean student, Boolean alumni) {
        String key = KEY_PREFIX + provider + ":" + userId;
        if (student == null && alumni == null) {
            redisTemplate.delete(key);
            return;
        }
        String value = (Boolean.TRUE.equals(student) ? "1" : "0") + (Boolean.TRUE.equals(alumni) ? "1" : "0");
        redisTemplate.opsForValue().set(key, value, TTL_MINUTES, TimeUnit.MINUTES);
    }

    /**
     * 연동을 마친 직후 적을 스위치 값 — 고른 값이 있으면 그것(못 고르는 값은 바로잡아서), 없으면 새 연동만 기본값.
     * 재연동(이미 있던 행)인데 고른 값이 없으면 null — 지금 스위치를 그대로 둔다.
     *
     * 네이버·카카오는 둘 다 끈 값도 그대로 적는다 — 달력의 '이 일정만 담기'가 자동 받기 없이 연동만 하고
     * 그 일정 하나만 넣을 때 쓴다 (PM 2026-12-09). 전부 받고 싶으면 나중에 설정·구독 창에서 스위치를 켠다.
     * 구글은 그 버튼이 연동을 쓰지 않으므로(구글 화면에서 추가) 예전대로 하나는 켠다.
     *
     * @param link 방금 저장한 연동 (users 조인으로 신분이 채워진 것)
     */
    public boolean[] decide(String provider, com.back.mypage.calendar.dto.CalendarLinkScope link, boolean newlyLinked) {
        boolean[] choice = consume(provider, link.getUserId());
        if (choice == null) {
            return newlyLinked ? com.back.mypage.calendar.dto.CalendarLinkScope.defaultsFor(link.getMemberType()) : null;
        }
        boolean alumni = choice[1] && link.canChooseAlumni();
        if (LINK_ONLY_PROVIDERS.contains(provider)) {
            return new boolean[]{choice[0], alumni};
        }
        boolean student = choice[0] || !link.canChooseAlumni(); // 재학생은 재학생 일정 하나뿐
        if (!student && !alumni) {
            return com.back.mypage.calendar.dto.CalendarLinkScope.defaultsFor(link.getMemberType());
        }
        return new boolean[]{student, alumni};
    }

    /** 받기 없이 연동만 할 수 있는 곳 — 달력의 '이 일정만 담기'가 연동 토큰으로 일정 하나를 넣는 네이버·카카오 */
    private static final java.util.Set<String> LINK_ONLY_PROVIDERS = java.util.Set.of("naver", "kakao");

    /** 꺼내고 지운다. 없으면 null — {student, alumni} */
    public boolean[] consume(String provider, Long userId) {
        String key = KEY_PREFIX + provider + ":" + userId;
        String value = redisTemplate.opsForValue().get(key);
        redisTemplate.delete(key);
        if (value == null || value.length() != 2) {
            return null;
        }
        return new boolean[]{value.charAt(0) == '1', value.charAt(1) == '1'};
    }
}
