package com.back.board.poll.service;

import com.back.board.dto.PostViewer;
import com.back.board.exception.BoardException;
import com.back.board.mapper.BoardMapper;
import com.back.board.service.BoardPolicyService;
import com.back.global.security.AuthUtils;
import com.back.poll.dto.PollResponse;
import com.back.poll.service.PollService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

/**
 * 게시글 투표하기 · 마감 (PM 2026-12-09).
 * 그 게시판을 읽을 수 있는 회원이면 누구나 투표한다(글쓰기 권한과 무관 — 공지 글 투표에도 회원이 참여한다).
 * 블라인드·삭제된 글의 투표는 막힌다.
 */
@Service
@RequiredArgsConstructor
public class PostPollService {

    private final BoardPolicyService boardPolicyService;
    private final BoardMapper boardMapper;
    private final PollService pollService;

    @Transactional
    public PollResponse vote(Long boardId, Long postId, List<Long> optionIds) {
        requireVisiblePost(boardId, postId);
        return pollService.vote(PollService.TARGET_POST, postId, AuthUtils.currentUserId(), optionIds);
    }

    /** 선택지 보태기 — 글쓴이가 '선택지 추가 허용'을 켠 투표만 */
    @Transactional
    public PollResponse addOption(Long boardId, Long postId, String label) {
        requireVisiblePost(boardId, postId);
        return pollService.addOption(PollService.TARGET_POST, postId, AuthUtils.currentUserId(), label);
    }

    @Transactional
    public PollResponse close(Long boardId, Long postId) {
        requireVisiblePost(boardId, postId);
        return pollService.close(PollService.TARGET_POST, postId, AuthUtils.currentUserId());
    }

    private void requireVisiblePost(Long boardId, Long postId) {
        boardPolicyService.requireReadable(boardId);
        // 글별 공개 범위상 못 보는 글의 투표도 없는 글과 같게 다룬다
        if (!boardMapper.existsNormalPostInBoard(postId, boardId, PostViewer.current())) {
            throw new BoardException("존재하지 않는 게시글입니다.", HttpStatus.NOT_FOUND);
        }
    }
}
