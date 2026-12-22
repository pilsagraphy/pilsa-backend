package com.back.board.service;

import com.back.board.dto.BoardPolicy;
import com.back.board.dto.BoardSummaryResponse;
import com.back.board.exception.BoardException;
import com.back.board.mapper.BoardMapper;
import com.back.global.security.AuthUtils;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.List;

/**
 * 게시판 정책 조회 + 접근 권한 판정.
 *
 * 권한은 URL 패턴이 아니라 데이터(boards.read_scope / write_level)로 판정한다.
 * 관리자가 새 게시판을 만들면 코드 변경 없이 그 게시판의 정책이 그대로 적용된다.
 */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class BoardPolicyService {

    private final BoardMapper boardMapper;

    /**
     * 게시판 목록 (네비게이션용).
     * 게시판이 데이터가 되었으므로 프론트가 메뉴를 하드코딩할 수 없어 이 API가 필요하다.
     *
     * 비로그인에게도 **어떤 게시판이 있는지는** 보여준다 — 메뉴가 통째로 비어 있으면
     * 처음 온 사람이 이 사이트에 뭐가 있는지 알 수 없다. 대신 이름과 노출 순서까지만이고,
     * 글 목록·상세는 `/api/user/boards/{id}/**` 가 로그인을 요구해 그대로 막힌다.
     * 클릭하면 프론트가 로그인 화면으로 보낸다.
     *
     * 로그인 사용자에게는 종전대로 read_scope 로 걸러 자기가 볼 수 있는 것만 준다.
     */
    public List<BoardSummaryResponse> getReadableBoards() {
        String memberType = AuthUtils.memberType();
        int adminLevel = AuthUtils.adminLevel();
        boolean anonymous = !AuthUtils.isLoggedIn();

        List<BoardSummaryResponse> result = new ArrayList<>();
        java.util.Set<String> anonymousNames = new java.util.HashSet<>();
        for (BoardPolicy policy : boardMapper.findBoardPolicies()) {
            if (!anonymous && !policy.canRead(memberType, adminLevel)) {
                continue;
            }
            // 이름: 관리자는 정본(재학생/동문회 공지게시판), 회원·비로그인은 회원용(공지게시판).
            // 비로그인은 같은 이름이 둘이면 하나만 — 누르면 로그인 뒤 각자 신분 쪽으로 간다(requireReadable 의 redirectBoardId)
            String boardName = anonymous ? policy.memberFacingName() : policy.displayNameFor(adminLevel);
            if (anonymous && !anonymousNames.add(boardName)) {
                continue;
            }
            BoardSummaryResponse summary = new BoardSummaryResponse();
            summary.setBoardId(policy.getBoardId());
            summary.setBoardName(boardName);
            summary.setDisplayOrder(policy.getDisplayOrder());
            summary.setReadScope(policy.getReadScope());
            // 비로그인은 글쓰기 버튼이 뜨면 안 된다 (canWrite 판정 자체가 로그인 전제라 명시적으로 false)
            summary.setCanWrite(!anonymous && policy.canWrite(memberType, adminLevel));
            summary.setAllowComment(policy.getAllowComment());
            summary.setAllowAttachment(policy.getAllowAttachment());
            summary.setCategoryMode(policy.getCategoryMode());
            summary.setAllowAnonymous(policy.getAllowAnonymous());
            summary.setAllowPrivateComment(policy.getAllowPrivateComment());
            summary.setAllowPostScope(policy.isPostScopeAllowed());
            result.add(summary);
        }
        return result;
    }

    // 게시판 조회 (삭제된 게시판은 없는 것으로 취급)
    public BoardPolicy get(Long boardId) {
        BoardPolicy policy = boardMapper.findBoardPolicy(boardId);
        if (policy == null) {
            throw new BoardException("존재하지 않는 게시판입니다. (boardId: " + boardId + ")", HttpStatus.NOT_FOUND);
        }
        return policy;
    }

    // 열람 권한 확인 후 정책 반환
    public BoardPolicy requireReadable(Long boardId) {
        BoardPolicy policy = get(boardId);
        String memberType = AuthUtils.memberType();
        int adminLevel = AuthUtils.adminLevel();
        if (!policy.canRead(memberType, adminLevel)) {
            // 같은 이름으로 보이는 내 쪽 게시판이 있으면 알려 준다 — 비로그인 때 '공지게시판'(재학생 쪽)을 누르고
            // 동문회 회원으로 로그인해 돌아온 경우, 프론트가 이 번호로 바로 옮겨 준다 (PM 2026-11-29)
            Long twin = findReadableTwin(policy, memberType, adminLevel);
            throw new BoardException("이 게시판을 열람할 권한이 없습니다.", HttpStatus.FORBIDDEN,
                    twin == null ? null : java.util.Map.of("redirectBoardId", twin));
        }
        return policy;
    }

    /** 회원용 이름이 같고 내가 읽을 수 있는 다른 게시판 (재학생 공지게시판 ↔ 동문회 공지게시판). 없으면 null */
    private Long findReadableTwin(BoardPolicy target, String memberType, int adminLevel) {
        if (memberType == null) {
            return null;
        }
        for (BoardPolicy other : boardMapper.findBoardPolicies()) {
            if (!other.getBoardId().equals(target.getBoardId())
                    && other.memberFacingName().equals(target.memberFacingName())
                    && other.canRead(memberType, adminLevel)) {
                return other.getBoardId();
            }
        }
        return null;
    }

    // 작성 권한 확인 후 정책 반환
    public BoardPolicy requireWritable(Long boardId) {
        BoardPolicy policy = get(boardId);
        if (!policy.canWrite(AuthUtils.memberType(), AuthUtils.adminLevel())) {
            throw new BoardException("이 게시판에 글을 등록할 권한이 없습니다.", HttpStatus.FORBIDDEN);
        }
        return policy;
    }
}
