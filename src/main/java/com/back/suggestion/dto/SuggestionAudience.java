package com.back.suggestion.dto;

import com.back.global.exception.BaseException;
import org.springframework.http.HttpStatus;

import java.util.List;

/**
 * 재학생 건의(STUDENT) · 동문회 건의(ALUMNI) — 작성자가 고른다 (PM 2026-12-09). 기본값은 본인 신분이지만 다른 쪽도 고를 수 있다.
 *
 * 누가 맡는가 (PM 2026-12-09): <b>관리 레벨과 무관하게 자기 신분 쪽 건의만</b> 보고 처리하고, 새 건의 알림도 그쪽만 받는다.
 * 재학생 관리자는 재학생 건의, 동문회 관리자는 동문회 건의. 공지·일정과 달리 레벨 3 도 예외가 없다 —
 * PM 이 처음엔 공지 규칙(레벨 3 은 양쪽)으로 정했다가 같은 날 "레벨 3 이어도 자기 신분에 맞춰서"로 바꿨다.
 */
public final class SuggestionAudience {

    public static final String STUDENT = "STUDENT";
    public static final String ALUMNI = "ALUMNI";

    private SuggestionAudience() {
    }

    public static String parse(String value) {
        String v = value == null ? "" : value.trim().toUpperCase();
        if (STUDENT.equals(v) || ALUMNI.equals(v)) {
            return v;
        }
        throw new BaseException("재학생 건의인지 동문회 건의인지 골라 주세요. (STUDENT · ALUMNI)", HttpStatus.BAD_REQUEST);
    }

    /** 이 관리자가 맡는 쪽 — 자기 신분 하나. 관리자가 아니면 빈 목록 */
    public static List<String> managedBy(String memberType, int adminLevel) {
        if (adminLevel >= 1 && (STUDENT.equals(memberType) || ALUMNI.equals(memberType))) {
            return List.of(memberType);
        }
        return List.of();
    }

    public static boolean canManage(String audience, String memberType, int adminLevel) {
        return managedBy(memberType, adminLevel).contains(audience);
    }

    public static String label(String audience) {
        return ALUMNI.equals(audience) ? "동문회" : "재학생";
    }
}
