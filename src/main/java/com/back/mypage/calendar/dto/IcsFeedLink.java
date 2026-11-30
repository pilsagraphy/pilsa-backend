package com.back.mypage.calendar.dto;

import lombok.Getter;
import lombok.Setter;

import java.time.LocalDateTime;

/**
 * 회원 전용 구독 주소 한 건 (user_calendar_feed) — 아이폰·맥 캘린더의 '구독'용 (PM 2026-11-30).
 *
 * 공개 구독 피드(/api/event/calendar.ics)는 애플 서버가 로그인 없이 가져가서 동문회 전용 일정을 넣을 수 없다.
 * 그래서 회원마다 추측할 수 없는 token 이 든 주소를 따로 주고, 그 주소로 들어온 요청은 token 의 주인 기준으로 거른다.
 * 신분은 매번 users 에서 읽으므로 졸업(재학생 → 동문회)해도 다시 구독할 필요가 없다.
 */
@Getter
@Setter
public class IcsFeedLink extends CalendarLinkScope {
    private Long userId;
    private String token;
    private LocalDateTime createdAt;
    private LocalDateTime lastFetchedAt;
}
