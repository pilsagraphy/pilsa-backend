package com.back.board.dto;

import lombok.Getter;
import lombok.Setter;

/**
 * 게시판 1건의 정책 (boards 테이블 1행).
 *
 * 예전에는 BoardType enum 이 boardId 1/2/3 을 하드코딩하고 있어서 관리자가 게시판을 새로 만들면
 * 코드 수정·재배포 전까지 동작하지 않았다. 이제 게시판 정책은 전부 이 DTO(=boards 행)로 온다.
 *
 *  - readScope  : 열람 대상 집합 MEMBER / STUDENT / ALUMNI  (신분 기준)
 *  - writeLevel : 작성에 필요한 최소 관리레벨 0~3            (관리레벨 기준)
 * 열람과 작성은 기준 축이 달라서 하나의 숫자로 합치지 않는다.
 *
 * 게시판에는 "전체 공개(ALL)"가 없다 — 어떤 게시판이든 최소한 로그인 회원이어야 열람할 수 있다.
 * 비로그인에게 열어야 하는 것은 게시판이 아니라 공개 리소스(/api/donations, /api/quotes/current, /api/event)다.
 */
@Getter
@Setter
public class BoardPolicy {

    public static final String SCOPE_MEMBER = "MEMBER";    // 로그인 회원 전체(재학생+졸업생)
    public static final String SCOPE_STUDENT = "STUDENT";  // 재학생 전용
    public static final String SCOPE_ALUMNI = "ALUMNI";    // 졸업생(동문) 전용

    private Long boardId;
    private String name;                  // 게시판 이름 (관리자 화면·관리 목록에 쓰는 정본, 예: 재학생 공지게시판)
    // 회원에게 보이는 이름 (비우면 name). 재학생·동문회 공지게시판을 회원에게는 둘 다 '공지게시판'으로 (PM 2026-11-29)
    private String memberName;
    private String readScope;
    private Integer writeLevel;
    private Integer displayOrder;
    private Boolean allowComment;         // 댓글 허용
    private Boolean allowAttachment;      // 첨부 허용
    private Boolean categoryMode;         // 카테고리 사용
    private Long defaultCategoryId;       // 카테고리 미선택 시 기본값 (null이면 미사용)
    private Boolean allowAnonymous;       // 익명 작성 허용
    private Boolean allowPrivateComment;  // 비밀댓글 허용
    private Boolean allowPostScope;       // 글별 공개 범위(전체/재학생/동문회) 선택 허용
    private String state;                 // normal / deleted

    /** 회원에게 보이는 이름 — member_name 이 있으면 그것, 없으면 name */
    public String memberFacingName() {
        return memberName != null && !memberName.isBlank() ? memberName : name;
    }

    /** 이 사람에게 보여줄 이름 — 관리자는 정본(재학생 공지게시판), 회원은 회원용(공지게시판) */
    public String displayNameFor(int adminLevel) {
        return adminLevel >= 1 ? name : memberFacingName();
    }

    /** 한 신분 전용 게시판인가 (재학생 전용 / 동문회 전용) */
    public boolean isScopedToOneType() {
        return SCOPE_STUDENT.equals(readScope) || SCOPE_ALUMNI.equals(readScope);
    }

    // 첨부파일 저장 경로: 게시판별 폴더를 board_id 로 규칙 생성 (새 게시판도 설정 없이 동작)
    public String uploadDir() {
        return "uploads/board-" + boardId;
    }

    public boolean isCommentAllowed() {
        return Boolean.TRUE.equals(allowComment);
    }

    public boolean isAttachmentAllowed() {
        return Boolean.TRUE.equals(allowAttachment);
    }

    public boolean isCategoryUsed() {
        return Boolean.TRUE.equals(categoryMode);
    }

    public boolean isAnonymousAllowed() {
        return Boolean.TRUE.equals(allowAnonymous);
    }

    public boolean isPrivateCommentAllowed() {
        return Boolean.TRUE.equals(allowPrivateComment);
    }

    /**
     * 글별 공개 범위를 쓸 수 있는 게시판인가.
     * 재학생·졸업생이 함께 보는(MEMBER) 게시판에서만 의미가 있다 — 이미 한쪽 신분 전용인 게시판은
     * 더 좁힐 대상이 없으므로 플래그가 켜져 있어도 쓰지 않는다.
     */
    public boolean isPostScopeAllowed() {
        return Boolean.TRUE.equals(allowPostScope) && SCOPE_MEMBER.equals(readScope);
    }

    /**
     * 이 게시판을 열람할 수 있는가.
     * 관리자(레벨 1 이상)는 운영 목적상 readScope 와 무관하게 열람 가능.
     */
    public boolean canRead(String memberType, int adminLevel) {
        if (adminLevel >= 1) {
            return true;
        }
        if (memberType == null) {
            return false; // 비로그인은 어떤 게시판도 열람 불가 (ALL 스코프 폐지)
        }
        if (SCOPE_MEMBER.equals(readScope)) {
            return true; // 재학생 + 졸업생
        }
        return readScope != null && readScope.equals(memberType); // STUDENT / ALUMNI 정확히 일치
    }

    /**
     * 이 게시판에 글을 쓸 수 있는가. 열람 가능이 전제이며, 관리레벨이 writeLevel 이상이어야 한다.
     * writeLevel = 0 이면 로그인 회원 누구나.
     *
     * 한 신분 전용 게시판(재학생/동문회)은 관리자라도 그 신분이어야 쓴다 — 재학생 공지는 재학생 관리자만,
     * 동문회 공지는 동문회 관리자만 (PM 2026-11-29). 관리자는 양쪽을 다 볼 수는 있다(canRead).
     * 관리 레벨 3 은 예외로 어느 쪽이든 쓴다.
     */
    public boolean canWrite(String memberType, int adminLevel) {
        if (!canRead(memberType, adminLevel)) {
            return false;
        }
        if (memberType == null) {
            return false; // 비로그인은 작성 불가
        }
        if (isScopedToOneType() && !readScope.equals(memberType) && adminLevel < 3) {
            return false;
        }
        return adminLevel >= (writeLevel == null ? 0 : writeLevel);
    }
}
