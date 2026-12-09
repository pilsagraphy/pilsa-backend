package com.back.admin.suggestion.dto;

import com.back.poll.dto.PollResponse;
import lombok.Getter;
import lombok.Setter;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

/** 관리자 의견 한 건 — 회원에게는 절대 나가지 않는다. 화면은 isMine 이면 오른쪽, 아니면 왼쪽(채팅처럼) */
@Getter
@Setter
public class SuggestionNoteResponse {
    private Long noteId;
    private Long authorId;
    private String authorName;
    private String content;
    private LocalDateTime createdAt;
    private Boolean isMine;
    private List<SuggestionFileResponse> files = new ArrayList<>();
    /** 투표 의견이면 그 투표 (아니면 null). 투표 의견은 content 가 null 이다 (PM 2026-12-09) */
    private PollResponse poll;
}
