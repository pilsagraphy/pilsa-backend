package com.back.suggestion.dto;

import com.back.global.exception.BaseException;
import org.springframework.http.HttpStatus;

/**
 * 건의사항 진행 상태 (PM 2026-12-09). suggestions.status 에 이름 그대로 저장한다. 바꾸는 것은 관리자뿐이다.
 *
 * 새 건의는 RECEIVED 로 시작한다. 관리자는 답변 전까지 RECEIVED · IN_PROGRESS · ON_HOLD 사이에서 바꾸고,
 * ANSWERED 는 답변을 등록할 때만 된다 — 답변은 한 번뿐이고 그 뒤로 상태도 굳는다 (PM 2026-12-09).
 * 회원은 등록한 건의를 고치거나 지울 수 없다 — 지우기는 관리 레벨 3 만 (AdminSuggestionService.delete).
 */
public enum SuggestionStatus {
    RECEIVED("접수"),
    IN_PROGRESS("진행 중"),
    ANSWERED("답변 완료"),
    ON_HOLD("보류");

    private final String label;

    SuggestionStatus(String label) {
        this.label = label;
    }

    public String label() {
        return label;
    }

    public static SuggestionStatus parse(String value) {
        if (value != null) {
            try {
                return valueOf(value.trim().toUpperCase());
            } catch (IllegalArgumentException ignored) {
                // 아래 공통 예외로
            }
        }
        throw new BaseException("진행 상태는 RECEIVED · IN_PROGRESS · ANSWERED · ON_HOLD 중 하나입니다.", HttpStatus.BAD_REQUEST);
    }
}
