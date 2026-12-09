package com.back.poll.dto;

import lombok.Getter;
import lombok.Setter;

/** poll_options 한 행 (내부용) */
@Getter
@Setter
public class PollOptionRow {
    private Long optionId;
    private Long pollId;
    private String label;
}
