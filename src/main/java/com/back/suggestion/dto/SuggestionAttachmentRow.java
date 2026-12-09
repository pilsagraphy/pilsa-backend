package com.back.suggestion.dto;

import lombok.Getter;
import lombok.Setter;

import java.time.LocalDateTime;

/**
 * suggestion_attachments 한 행 — 건의 본문 이미지(inline) · 첨부(attachment). 게시판 attachments 와 같은 선업로드 방식이다:
 * 파일을 고른 즉시(본문 이미지) 또는 저장 직전(첨부) 올리고, 건의 저장 때 suggestion_id 를 채워 연결한다.
 * 조회용 조인 값(suggestionUserId · audience · suggestionState)은 내려받기 권한 판정에만 쓴다.
 */
@Getter
@Setter
public class SuggestionAttachmentRow {
    private Long attachmentId;
    private Long suggestionId;     // NULL = 아직 건의에 연결되지 않은 선업로드
    private Long uploaderId;
    private String usageType;      // inline(본문 이미지) / attachment(첨부 목록)
    private String fileName;
    private String fileUrl;
    private String contentType;
    private Long fileSize;
    private Boolean isImage;
    private String state;
    private LocalDateTime createdAt;

    private Long suggestionUserId;
    private String audience;
    private String suggestionState;
}
