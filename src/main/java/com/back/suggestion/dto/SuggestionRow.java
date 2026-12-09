package com.back.suggestion.dto;

import lombok.Getter;
import lombok.Setter;

import java.time.LocalDateTime;

/**
 * suggestions 한 행 (회원·관리자 상세 공용). 작성자 이름은 관리자 화면에서만 내보낸다.
 * 관리자 의견(suggestion_notes)은 여기 없다 — 회원에게 절대 보이면 안 되므로 관리자 상세에서만 따로 읽는다.
 */
@Getter
@Setter
public class SuggestionRow {
    private Long suggestionId;
    private Long userId;            // 작성자
    private String authorName;      // users.name (탈퇴하면 '탈퇴한 회원')
    private String authorMemberType;
    private String audience;
    private String category;
    private String title;
    private String content;
    private String status;
    private String answer;          // 회원에게 보이는 최종 답변 (없으면 null)
    private Long answeredBy;
    private String answeredByName;
    private LocalDateTime answeredAt;
    private String state;           // normal / deleted
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;
}
