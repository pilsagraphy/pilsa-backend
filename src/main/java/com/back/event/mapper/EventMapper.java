package com.back.event.mapper;

import com.back.event.dto.*;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.util.List;

@Mapper
public interface EventMapper {

    // 1. 일정 목록 조회 (회원 달력). includeAlumni=false 면 동문회 전용 일정을 뺀다
    List<EventDataResponse> findEventsByPeriod(@Param("from") String from, @Param("to") String to,
                                               @Param("includeAlumni") boolean includeAlumni);

    // 2. 캘린더 구독(ICS) 피드용 전체 일정 — 공개 피드라 동문회 전용은 빠진다
    List<EventCalendarRow> findAllForCalendar();

    // 2-1. 회원 전용 구독 피드용 — 동문회 전용 포함 전부 (받을 일정은 서비스가 거른다)
    List<EventCalendarRow> findAllForCalendarIncludingAlumni();

    // 3. 단일 일정 ICS 용 — 없거나 삭제된 일정이면 null
    EventCalendarRow findOneForCalendar(@Param("eventId") Long eventId, @Param("includeAlumni") boolean includeAlumni);

    // 4. 일정 상세 조회 — includeAlumni=false 면 동문회 전용 일정은 없는 것으로(null)
    EventDataResponse findEventById(@Param("eventId") Long eventId, @Param("includeAlumni") boolean includeAlumni);

    // 5. 일정 카테고리 목록 (is_active=1 만)
    List<EventCategoryResponse> findActiveEventCategories();

    // 6. 여러 일정의 이미지 한 번에 (목록 조회에서 N+1 을 피한다)
    List<EventImageRow> findImagesByEventIds(@Param("eventIds") List<Long> eventIds);

    // 7. 이미지 한 장 (공개 다운로드용 — 소속 일정 state 도 함께)
    EventImageRow findImageRow(@Param("imageId") Long imageId);
}