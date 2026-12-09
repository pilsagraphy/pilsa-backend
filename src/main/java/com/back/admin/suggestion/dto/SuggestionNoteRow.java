package com.back.admin.suggestion.dto;

import lombok.Getter;
import lombok.Setter;

/** 의견 저장(생성 키 회수)·삭제 판정용 행 */
@Getter
@Setter
public class SuggestionNoteRow {
    private Long noteId;
    private Long suggestionId;
    private Long userId;
    private String content;
    private String state;
}
