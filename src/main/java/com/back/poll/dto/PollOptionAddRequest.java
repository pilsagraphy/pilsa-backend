package com.back.poll.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class PollOptionAddRequest {

    @Schema(description = "보탤 선택지 (100자, 같은 글자 중복 불가)", example = "일요일 점심")
    private String label;
}
