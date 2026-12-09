package com.back.suggestion.dto;

import lombok.Getter;
import lombok.Setter;

import java.time.LocalDateTime;

/** 내 건의사항 목록 한 줄 — 진행 상태 · 분류 · 제목 (audience 는 화면에 안 쓰지만 그대로 내린다) */
@Getter
@Setter
public class SuggestionListItem {
    private Long suggestionId;
    private String audience;       // STUDENT / ALUMNI
    private String category;       // SuggestionCategory 이름
    private String title;
    private String status;         // SuggestionStatus 이름
    private Boolean hasAnswer;     // 회원에게 보이는 답변이 있는가
    private Boolean hasImage;      // 본문 이미지가 있는가 — 게시판 목록처럼 제목 뒤 아이콘
    private Boolean hasAttachment; // 첨부파일이 있는가 — 제목 뒤 클립
    private LocalDateTime createdAt;
    private LocalDateTime answeredAt;
}
