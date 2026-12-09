package com.back.poll.dto;

import lombok.Getter;
import lombok.Setter;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

/**
 * 투표 상태 — 게시글 상세의 poll, 의견란 의견의 poll, 투표하기·마감 응답이 같은 모양이다.
 *
 * 결과(표 수)는 마감 전에도 늘 보인다 (PM 2026-12-09). 익명 투표면 options[].voters 는 null.
 */
@Getter
@Setter
public class PollResponse {
    private Long pollId;
    private String question;
    private Boolean allowMultiple;
    private Boolean isAnonymous;
    /** 선택지 추가 허용 — 만든 사람이 켰으면 투표하는 사람도 선택지를 보탤 수 있다 */
    private Boolean allowAddOption;
    /** 지금 선택지를 보탤 수 있는가 — 허용 + 마감 전 + 10개 미만 */
    private Boolean canAddOption;
    /** 마감됨 — 만든 사람이 마감하면 더는 고르거나 바꿀 수 없다 */
    private Boolean closed;
    private LocalDateTime closedAt;
    /** 참여한 사람 수 (여러 개 고르기여도 사람 단위) */
    private Integer voterCount;
    /** 내가 고른 선택지 — 안 골랐으면 빈 목록 */
    private List<Long> myOptionIds = new ArrayList<>();
    /** 마감 버튼 — 투표를 만든 사람(글쓴이)만, 마감 전에만 */
    private Boolean canClose;
    private List<PollOptionResponse> options = new ArrayList<>();
}
