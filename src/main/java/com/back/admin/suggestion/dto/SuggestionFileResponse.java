package com.back.admin.suggestion.dto;

import lombok.Getter;
import lombok.Setter;

/** 관리자 의견에 붙은 파일 — 주소는 관리자 전용 조회 API (/api/admin/suggestions/files/{fileId}) */
@Getter
@Setter
public class SuggestionFileResponse {
    private Long fileId;
    private Long noteId;
    private String fileName;
    private Long fileSize;
    private Boolean isImage;
    private String url;
}
