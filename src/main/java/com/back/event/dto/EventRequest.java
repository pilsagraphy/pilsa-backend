package com.back.event.dto;

import lombok.Getter;
import lombok.Setter;

// 등록 요청
@Getter
@Setter
public class EventRequest {
    private String title;
    private String category;
    private String description;

    // 대상 — STUDENT(재학생) / ALUMNI(동문회 전용) / MEMBER(전체). 신분별로 고를 수 있는 값이 다르다 (EventAudience.manageable)
    private String audience;
    private String startDate;
    private String endDate;

    // 'HH:mm'. 비우면 종일 일정으로 저장한다 (start_at·end_at 의 시각이 00:00:00)
    private String startTime;
    private String endTime;

    // 알림 보내기 여부 — 관리자가 정한다. null 이면 등록은 보내고 수정은 안 보낸다
    private Boolean notify;

    // 알림 대상 — NONE / STUDENT / ALUMNI / MEMBER (NotifyTarget). 보내오면 notify 보다 우선한다
    private String notifyTarget;

    private Long eventId;
}