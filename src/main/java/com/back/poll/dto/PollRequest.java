package com.back.poll.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.util.ArrayList;
import java.util.List;

/**
 * 투표 만들기 (PM 2026-12-09) — 게시글 등록·수정(multipart 의 poll.question · poll.options[0] …),
 * 임시저장(JSON 의 poll), 의견란 투표(JSON 본문)가 같은 모양을 쓴다.
 *
 * 하나만 고르기/여러 개 고르기, 익명/공개, 선택지 추가 허용은 투표를 만드는 사람이 정한다.
 */
@Getter
@Setter
@NoArgsConstructor
public class PollRequest {

    @Schema(description = "투표 제목 (필수, 100자)", example = "다음 정기모임 날짜")
    private String question;

    @Schema(description = "선택지 (2~10개, 각 100자, 같은 글자 중복 불가)", example = "[\"금요일 저녁\", \"토요일 오후\"]")
    private List<String> options = new ArrayList<>();

    // Boolean 래퍼 — primitive boolean + isXxx/allowXxx 조합은 폼 키 바인딩이 어긋난다 (CLAUDE.md 규칙)
    @Schema(description = "여러 개 고르기 허용 (기본 false = 하나만)", example = "false")
    private Boolean allowMultiple = false;

    @Schema(description = "익명 투표 (기본 false = 누가 골랐는지 보임)", example = "false")
    private Boolean isAnonymous = false;

    @Schema(description = "선택지 추가 허용 — 켜면 투표하는 사람도 선택지를 보탤 수 있다 (기본 false, 전체 10개까지)", example = "false")
    private Boolean allowAddOption = false;
}
