package com.back.admin.suggestion.dto;

import lombok.Getter;
import lombok.Setter;

/** 의견 첨부 저장·조회용 행 (suggestion_files + 의견·건의 상태) */
@Getter
@Setter
public class SuggestionFileRow {
    private Long fileId;
    private Long noteId;
    private Long suggestionId;
    private String fileName;
    private String fileUrl;       // 물리 경로 /uploads/suggestion/{suggestionId}/...
    private String contentType;
    private Long fileSize;
    private Boolean isImage;
    // 조회 때만 채워진다
    private String audience;
    private String noteState;
    private String suggestionState;
}
