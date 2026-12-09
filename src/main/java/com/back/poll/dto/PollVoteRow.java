package com.back.poll.dto;

import lombok.Getter;
import lombok.Setter;

/** poll_votes 한 행 + 고른 사람 이름 (내부용). 표 수 · 참여 인원 · 내 선택 · 공개 투표 명단을 이것 하나로 만든다 */
@Getter
@Setter
public class PollVoteRow {
    private Long pollId;
    private Long optionId;
    private Long userId;
    private String name;
}
