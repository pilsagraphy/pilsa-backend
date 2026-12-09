package com.back.suggestion.dto;

import lombok.Getter;
import lombok.Setter;

/** 건의 상세의 첨부파일 목록 한 줄 — 게시판 상세 attachments 와 같은 이름(originName) */
@Getter
@Setter
public class SuggestionAttachmentResponse {
    private Long attachmentId;
    private String originName;
    private Long fileSize;
    private Boolean isImage;
    private String url;            // /api/user/suggestions/files/{attachmentId} — 인증 필요
}
