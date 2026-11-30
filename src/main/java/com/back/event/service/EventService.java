package com.back.event.service;

import com.back.event.dto.*;

import java.util.List;

public interface EventService {

    // 1. 일정 목록 조회 (Public)
    EventPageResponse getEventsByPeriod(String from, String to);

    // 2. 구글 캘린더 구독용 iCalendar(ICS) 피드 (Public)
    //    한 번 구독하면 이후 등록/수정되는 일정이 구독자 캘린더에 자동 반영된다
    String buildCalendarFeed();

    // 2-1. 회원 전용 구독 피드 — 대상(audience)마다 넣을지 정하는 기준을 받아 거른다 (아이폰 '내 전용 주소')
    String buildCalendarFeed(java.util.function.Predicate<String> includeAudience, String calendarName);

    // 3. 일정 1건짜리 ICS (Public) — 구독 경로가 없는 안드로이드에서 "이 일정만 담기" 용
    //    동문회 전용 일정은 볼 수 있는 사람(로그인한 동문회 회원·관리자)에게만
    String buildEventFeed(Long eventId);

    // 3-1. 연동 캘린더에 넣을 일정 1건 ICS — 요청자 판정 없이 (받는 사람은 연동 쪽이 고른다)
    String buildEventFeedForSync(Long eventId);

    // 4. 일정 상세 조회 (Public)
    EventResponse getEventById(Long eventId);

    // 5. 일정 카테고리 목록 (Public)
    List<EventCategoryResponse> getEventCategories();

    // 6. 일정 이미지 한 장 내려주기 (Public) — 없거나 지워졌으면 404
    EventImageRow getImageForDownload(Long imageId);
}
