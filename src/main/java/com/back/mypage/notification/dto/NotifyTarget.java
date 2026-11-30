package com.back.mypage.notification.dto;

import com.back.global.exception.BaseException;
import org.springframework.http.HttpStatus;

import java.util.ArrayList;
import java.util.List;

/**
 * 일정 등록·중요 글 알림을 누구에게 보낼지 (PM 2026-11-29).
 *
 *  - STUDENT : 재학생에게만
 *  - ALUMNI  : 동문회에게만
 *  - MEMBER  : 전체 회원
 * 관리 레벨 1·2 는 자기 신분 쪽으로만 받는다 — 재학생 관리자는 동문회 공지 알림을 받지 않는다. 레벨 3 은 양쪽 다 받는다 (PM 2026-11-30).
 *
 * 누가 어느 쪽에 보낼 수 있는가:
 *  - 볼 수 없는 사람에게는 못 보낸다 (동문회 전용 일정 → 동문회만, 재학생 공지 → 재학생만)
 *  - 관리 레벨 1·2 는 자기 신분에게만 — 재학생 관리자가 동문회에, 동문회 관리자가 재학생에 보내지 않는다
 *  - 관리 레벨 3 은 예외로 볼 수 있는 쪽 어디에나 (전체 포함)
 * 요청에 대상이 없으면(옛 화면) notify 참/거짓만 보고 {@link #defaultTarget} 으로 보낸다.
 */
public final class NotifyTarget {

    public static final String NONE = "NONE";
    public static final String STUDENT = "STUDENT";
    public static final String ALUMNI = "ALUMNI";
    public static final String MEMBER = "MEMBER";

    private NotifyTarget() {
    }

    /**
     * 이 관리자가 고를 수 있는 대상 (NONE 제외, 넓은 쪽이 뒤).
     *
     * @param visibleScope 내용을 볼 수 있는 쪽 — STUDENT / ALUMNI / MEMBER(둘 다)
     */
    public static List<String> allowed(String memberType, int adminLevel, String visibleScope) {
        boolean studentVisible = !ALUMNI.equals(visibleScope);
        boolean alumniVisible = !STUDENT.equals(visibleScope);
        List<String> result = new ArrayList<>();
        if (adminLevel >= 3) {
            if (studentVisible) result.add(STUDENT);
            if (alumniVisible) result.add(ALUMNI);
            if (studentVisible && alumniVisible) result.add(MEMBER);
            return result;
        }
        if (adminLevel < 1) {
            return result;
        }
        if (STUDENT.equals(memberType) && studentVisible) result.add(STUDENT);
        if (ALUMNI.equals(memberType) && alumniVisible) result.add(ALUMNI);
        return result;
    }

    /** 대상을 안 보내온 요청의 기본값 — 레벨 3 은 볼 수 있는 쪽 전부, 나머지는 자기 신분 (없으면 null = 안 보냄) */
    public static String defaultTarget(String memberType, int adminLevel, String visibleScope) {
        List<String> allowed = allowed(memberType, adminLevel, visibleScope);
        return allowed.isEmpty() ? null : allowed.get(allowed.size() - 1);
    }

    /**
     * 요청 값을 실제로 보낼 대상으로 바꾼다. null 이면 안 보낸다.
     *
     * @param requested    화면이 고른 대상 (NONE/STUDENT/ALUMNI/MEMBER, 없으면 null)
     * @param legacyNotify 옛 화면의 알림 체크박스 (없으면 null)
     * @param sendByDefault 둘 다 비었을 때 보낼지 (등록은 보냄, 수정은 안 보냄 — 예전 규칙)
     */
    public static String resolve(String requested, Boolean legacyNotify, boolean sendByDefault,
                                 String memberType, int adminLevel, String visibleScope) {
        if (requested != null && !requested.isBlank()) {
            String target = requested.trim().toUpperCase();
            if (NONE.equals(target)) {
                return null;
            }
            if (!allowed(memberType, adminLevel, visibleScope).contains(target)) {
                throw new BaseException(rejectMessage(target), HttpStatus.FORBIDDEN);
            }
            return target;
        }
        boolean send = legacyNotify != null ? legacyNotify : sendByDefault;
        return send ? defaultTarget(memberType, adminLevel, visibleScope) : null;
    }

    private static String rejectMessage(String target) {
        return switch (target) {
            case STUDENT -> "재학생에게 알림을 보낼 수 없습니다.";
            case ALUMNI -> "동문회에 알림을 보낼 수 없습니다.";
            case MEMBER -> "전체 회원에게 알림을 보낼 수 없습니다.";
            default -> "알 수 없는 알림 대상입니다. (NONE · STUDENT · ALUMNI · MEMBER)";
        };
    }
}
