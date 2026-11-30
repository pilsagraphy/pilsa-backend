package com.back.event.dto;

import java.util.List;

/**
 * 일정 대상 (events.audience) — 누구의 일정인가 (PM 2026-11-29).
 *
 *  - STUDENT : 재학생 일정. 지금까지의 일정이 전부 이것이다. 비로그인 공개
 *  - ALUMNI  : 동문회 전용. 로그인한 동문회 회원과 관리자에게만 보인다 — 재학생·비로그인에게는 있다는 것조차 안 보인다
 *  - MEMBER  : 전체(재학생 + 동문회). 비로그인 공개
 *
 * 공개 여부는 ALUMNI 만 다르다. STUDENT 와 MEMBER 의 차이는 "누구의 메인 달력에 기본으로 뜨는가"와
 * 연동 캘린더에 누구에게 들어가는가다 (동문회 회원 메인 달력은 ALUMNI + MEMBER 가 기본, STUDENT 는 체크박스로).
 *
 * 등록·수정·삭제 권한은 신분을 따른다 — 재학생 관리자는 STUDENT, 동문회 관리자는 ALUMNI·MEMBER.
 * 관리 레벨 3 은 예외로 셋 다 다룬다.
 */
public final class EventAudience {

    public static final String STUDENT = "STUDENT";
    public static final String ALUMNI = "ALUMNI";
    public static final String MEMBER = "MEMBER";

    private static final List<String> ALL = List.of(STUDENT, ALUMNI, MEMBER);
    private static final List<String> ALUMNI_MANAGED = List.of(ALUMNI, MEMBER);
    private static final List<String> STUDENT_MANAGED = List.of(STUDENT);

    private EventAudience() {
    }

    public static boolean isValid(String audience) {
        return audience != null && ALL.contains(audience);
    }

    /** 동문회 전용 일정을 볼 수 있는가 — 동문회 회원과 관리자(레벨 1 이상) */
    public static boolean canSeeAlumni(String memberType, int adminLevel) {
        return adminLevel >= 1 || ALUMNI.equals(memberType);
    }

    /** 이 일정을 볼 수 있는가. 대상이 비어 있으면(옛 행) 재학생 일정으로 본다 */
    public static boolean isVisible(String audience, String memberType, int adminLevel) {
        return !ALUMNI.equals(audience) || canSeeAlumni(memberType, adminLevel);
    }

    /** 이 관리자가 등록·수정·삭제할 수 있는 대상 목록 (앞의 것이 기본값) */
    public static List<String> manageable(String memberType, int adminLevel) {
        if (adminLevel >= 3) {
            return ALL;
        }
        if (adminLevel < 1) {
            return List.of();
        }
        return ALUMNI.equals(memberType) ? ALUMNI_MANAGED : STUDENT_MANAGED;
    }

    /** 대상 표시 — 알림·로그 문구용 */
    public static String label(String audience) {
        if (ALUMNI.equals(audience)) return "동문회 전용";
        if (MEMBER.equals(audience)) return "전체";
        return "재학생";
    }
}
