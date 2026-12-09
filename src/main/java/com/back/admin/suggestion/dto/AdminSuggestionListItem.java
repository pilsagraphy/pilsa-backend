package com.back.admin.suggestion.dto;

import lombok.Getter;
import lombok.Setter;

import java.time.LocalDateTime;

/** 관리자 건의사항 목록 한 줄 */
@Getter
@Setter
public class AdminSuggestionListItem {
    private Long suggestionId;
    private String audience;          // STUDENT / ALUMNI
    private String category;          // SuggestionCategory 이름
    private String title;
    private String status;            // SuggestionStatus 이름
    private String authorName;        // 작성자 이름 (탈퇴하면 '탈퇴한 회원')
    private String authorMemberType;  // 작성자 신분 — 재학생이 동문회 건의를 쓸 수도 있어서 따로 준다
    private Integer noteCount;        // 의견란(관리자끼리) 의견 수 (지운 의견 제외)
    private Boolean hasAnswer;
    private Boolean hasImage;         // 본문 이미지가 있는지 — 제목 옆 아이콘 (회원 목록과 같다)
    private Boolean hasAttachment;    // 첨부파일이 있는지
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;
}
