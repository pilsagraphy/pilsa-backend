package com.back.suggestion.dto;

import lombok.Getter;
import lombok.Setter;

import java.util.List;

/**
 * 건의사항 작성 요청 — 등록 뒤에는 고치거나 지울 수 없다 (PM 2026-12-09).
 * 본문은 게시판 글과 같은 마크다운이고, 본문 이미지 · 첨부는 먼저 POST /api/user/suggestions/files 로 올린 뒤 id 로 붙인다.
 */
@Getter
@Setter
public class SuggestionSaveRequest {
    private String audience;            // STUDENT(재학생 건의) / ALUMNI(동문회 건의)
    private String category;            // SuggestionCategory 이름
    private String title;               // 100자 이내
    private String content;             // 마크다운, 20000자 이내
    private List<Long> attachmentIds;   // 선업로드한 첨부 · 본문 이미지 id (본문에 남은 이미지는 서버도 찾아 붙인다)
}
