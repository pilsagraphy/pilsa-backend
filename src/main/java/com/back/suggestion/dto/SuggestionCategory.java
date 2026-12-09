package com.back.suggestion.dto;

import com.back.global.exception.BaseException;
import org.springframework.http.HttpStatus;

/**
 * 건의사항 분류 (PM 2026-12-09 — 작성 화면 드롭다운 순서 그대로). suggestions.category 에 이름 그대로 저장한다.
 * 화면 이름은 프론트 상수(constants/suggestion.js)가 같은 표를 갖는다. 알림 문구처럼 서버가 이름을 써야 할 때만 label() 을 쓴다.
 */
public enum SuggestionCategory {
    OPERATION("운영"),
    PARTY("개총/종총"),
    MT("MT"),
    MEETING("정기모임"),
    STUDY("제작스터디"),
    CURATION("큐레이션"),
    INSTAGRAM("인스타"),
    HOMEPAGE("홈페이지"),
    ETC("기타");

    private final String label;

    SuggestionCategory(String label) {
        this.label = label;
    }

    public String label() {
        return label;
    }

    public static SuggestionCategory parse(String value) {
        if (value != null) {
            try {
                return valueOf(value.trim().toUpperCase());
            } catch (IllegalArgumentException ignored) {
                // 아래 공통 예외로
            }
        }
        throw new BaseException("분류를 골라 주세요. (OPERATION · PARTY · MT · MEETING · STUDY · CURATION · INSTAGRAM · HOMEPAGE · ETC)",
                HttpStatus.BAD_REQUEST);
    }
}
