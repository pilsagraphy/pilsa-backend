package com.back.mypage.calendar.dto;

import com.back.event.dto.EventAudience;
import lombok.Getter;
import lombok.Setter;

/**
 * 연동 캘린더(구글·네이버·카카오) 한 건이 어떤 일정을 받는가 (PM 2026-11-29).
 *
 * 연동마다 두 스위치가 있다 — 재학생 일정 받기(sync_student) · 동문회 일정 받기(sync_alumni).
 *  - 재학생 일정(STUDENT) : 재학생 스위치가 켜져 있으면
 *  - 동문회 전용(ALUMNI)  : 동문회 스위치가 켜져 있고, 동문회 전용 일정을 볼 수 있는 사람(동문회 회원·관리자)이면
 *  - 전체(MEMBER)         : 둘 중 하나만 켜져 있어도
 * 동문회 스위치는 동문회 회원·관리자만 고를 수 있다 — 재학생은 재학생 스위치 하나뿐이고, 그것을 끄는 것이 곧 연동 해제다.
 *
 * memberType · adminLevel 은 users 를 조인해 매번 최신값으로 읽는다 (졸업으로 신분이 바뀌어도 바로 맞게).
 */
@Getter
@Setter
public abstract class CalendarLinkScope {

    private Boolean syncStudent;
    private Boolean syncAlumni;
    private String memberType;
    private Integer adminLevel;

    /** 각 연동 행의 회원 번호 (하위 클래스의 user_id) */
    public abstract Long getUserId();

    public boolean studentOn() {
        return Boolean.TRUE.equals(syncStudent);
    }

    public boolean alumniOn() {
        return Boolean.TRUE.equals(syncAlumni);
    }

    /** 동문회 스위치를 고를 수 있는가 (= 동문회 전용 일정을 볼 수 있는가) */
    public boolean canChooseAlumni() {
        return EventAudience.canSeeAlumni(memberType, adminLevel == null ? 0 : adminLevel);
    }

    /** 이 일정을 볼 수 있는가 — 못 보는 일정(대상을 동문회 전용으로 바꾼 경우)은 캘린더에서 빼야 한다 */
    public boolean canSee(String audience) {
        return EventAudience.isVisible(audience, memberType, adminLevel == null ? 0 : adminLevel);
    }

    /** 지금 스위치로 이 일정을 받는가 */
    public boolean wants(String audience) {
        return wants(audience, studentOn(), alumniOn());
    }

    /** 스위치를 바꿔 본다면 이 일정을 받는가 — 스위치 변경 전후 차이(새로 넣을 것·뺄 것) 계산용 */
    public boolean wants(String audience, boolean student, boolean alumni) {
        boolean alumniEffective = alumni && canChooseAlumni();
        if (EventAudience.ALUMNI.equals(audience)) {
            return alumniEffective;
        }
        if (EventAudience.MEMBER.equals(audience)) {
            return student || alumniEffective;
        }
        return student; // STUDENT (대상이 비어 있는 옛 행도 재학생 일정)
    }

    /**
     * 연동할 때 고른 값이 없을 때의 기본값 — 재학생은 재학생 일정, 동문회 회원은 동문회 일정만.
     * (이미 연동해 둔 동문회 회원도 처음엔 동문회 일정만 — PM 2026-11-29)
     */
    public static boolean[] defaultsFor(String memberType) {
        return EventAudience.ALUMNI.equals(memberType) ? new boolean[]{false, true} : new boolean[]{true, false};
    }
}
