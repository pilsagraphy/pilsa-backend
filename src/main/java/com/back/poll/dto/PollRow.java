package com.back.poll.dto;

import lombok.Getter;
import lombok.Setter;

import java.time.LocalDateTime;

/** polls 한 행 (내부용) */
@Getter
@Setter
public class PollRow {
    private Long pollId;
    private String targetType;
    private Long targetId;
    /** 만든 사람 — 게시글 투표는 글쓴이, 의견란 투표는 그 의견을 쓴 관리자. 마감은 이 사람만 */
    private Long userId;
    private String question;
    private Boolean allowMultiple;
    private Boolean isAnonymous;
    private Boolean allowAddOption;
    private LocalDateTime closedAt;
    private String state;
}
