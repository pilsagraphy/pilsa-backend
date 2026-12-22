package com.back.board.dto;

import com.back.global.security.AuthUtils;
import lombok.Getter;

/**
 * 글을 보려는 사람 (글별 공개 범위 posts.read_scope 판정용).
 *
 * 게시판 열람 권한(boards.read_scope)을 통과한 뒤, 글 한 건마다 한 번 더 거르는 기준이다.
 * 볼 수 있는 경우: 관리자 / 전체 공개(MEMBER) 글 / 내 신분과 같은 범위의 글 / 내가 쓴 글.
 * 내가 쓴 글을 예외로 두는 이유 — 재학생 전용으로 쓴 뒤 졸업해 신분이 바뀌어도 자기 글은 남아야 한다.
 *
 * SQL 쪽 같은 규칙은 BoardMapper.xml 의 postVisibleTo 조각이다. 둘은 항상 같이 고친다.
 */
@Getter
public class PostViewer {

    private final Long userId;
    private final String memberType;
    private final boolean admin;

    public PostViewer(Long userId, String memberType, boolean admin) {
        this.userId = userId;
        this.memberType = memberType;
        this.admin = admin;
    }

    public static PostViewer current() {
        return new PostViewer(AuthUtils.currentUserId(), AuthUtils.memberType(), AuthUtils.isAdmin());
    }

    public boolean canSee(String postReadScope, Long authorId) {
        if (admin || postReadScope == null || BoardPolicy.SCOPE_MEMBER.equals(postReadScope)) {
            return true;
        }
        return postReadScope.equals(memberType) || (userId != null && userId.equals(authorId));
    }
}
