package com.back.poll.dto;

import lombok.Getter;
import lombok.Setter;

import java.util.List;

@Getter
@Setter
public class PollOptionResponse {
    private Long optionId;
    private String label;
    private Integer voteCount;
    /** 고른 사람 이름 (고른 순서) — 익명 투표면 null */
    private List<String> voters;
}
