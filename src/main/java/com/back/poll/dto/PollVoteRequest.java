package com.back.poll.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Getter;
import lombok.Setter;

import java.util.ArrayList;
import java.util.List;

@Getter
@Setter
public class PollVoteRequest {

    @Schema(description = "고른 선택지 id. 하나만 고르기 투표는 1개까지. 빈 목록이면 내 표를 거둔다 (마감 전까지 언제든 바꿀 수 있다)",
            example = "[12]")
    private List<Long> optionIds = new ArrayList<>();
}
