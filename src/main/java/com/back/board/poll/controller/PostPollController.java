package com.back.board.poll.controller;

import com.back.board.poll.service.PostPollService;
import com.back.poll.dto.PollOptionAddRequest;
import com.back.poll.dto.PollResponse;
import com.back.poll.dto.PollVoteRequest;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequiredArgsConstructor
@RequestMapping("/api/user/boards/{boardId}/posts/{postId}/poll")
@Tag(name = "게시글 투표", description = "게시글에 붙은 투표 — 투표하기·바꾸기·거두기, 선택지 보태기, 마감(글쓴이). 투표 만들기·고치기는 글 등록·수정의 poll 로")
public class PostPollController {

    private final PostPollService postPollService;

    @Operation(summary = "투표하기 · 바꾸기 · 거두기", description = """
            그 게시판을 읽을 수 있는 회원 누구나. 마감 전까지 몇 번이든 바꿀 수 있다 (PM 2026-12-09).
            ```json
            {"optionIds":[12]}
            ```
            - 하나만 고르기 투표는 1개까지, 여러 개 고르기는 여러 개. 빈 목록이면 내 표를 거둔다
            - 응답은 게시글 상세의 poll 과 같은 모양 (결과는 마감 전에도 보인다)

            ### 응답 예시
            ```json
            {"pollId":5,"question":"다음 정기모임 날짜","allowMultiple":false,"isAnonymous":false,
             "allowAddOption":true,"canAddOption":true,"closed":false,"closedAt":null,"voterCount":3,"myOptionIds":[12],"canClose":false,
             "options":[{"optionId":12,"label":"금요일 저녁","voteCount":2,"voters":["김재학","박건희"]},
                        {"optionId":13,"label":"토요일 오후","voteCount":1,"voters":["이동문"]}]}
            ```
            - voters: 공개 투표만 (고른 순서). 익명 투표면 null
            - canClose: 투표를 만든 사람(글쓴이)이고 마감 전일 때만 true
            - allowAddOption: 글쓴이가 선택지 추가를 허용했는가 / canAddOption: 지금 보탤 수 있는가(허용 + 마감 전 + 10개 미만)

            실패: 400 {"message":"하나만 고를 수 있는 투표예요."} · {"message":"이 투표에 없는 선택지예요."}
                 404 {"message":"투표를 찾을 수 없어요."} · 409 {"message":"마감된 투표예요."}
            """)
    @PutMapping("/vote")
    public ResponseEntity<PollResponse> vote(
            @Parameter(description = "게시판 id", example = "2") @PathVariable Long boardId,
            @Parameter(description = "게시글 id", example = "120") @PathVariable Long postId,
            @RequestBody PollVoteRequest request) {
        return ResponseEntity.ok(postPollService.vote(boardId, postId, request.getOptionIds()));
    }

    @Operation(summary = "선택지 보태기", description = """
            글쓴이가 '선택지 추가 허용'을 켠 투표에서, 그 게시판을 읽을 수 있는 회원 누구나 (PM 2026-12-10). 마감 전, 전체 10개까지.
            표가 생긴 뒤에도 보탤 수 있다 — 이미 던진 표는 그대로다. 보탠 선택지는 고치거나 뺄 수 없다.
            ```json
            {"label":"일요일 점심"}
            ```
            응답은 vote 와 같은 모양 (보탠 선택지가 맨 뒤에 붙는다. 자동으로 투표되지는 않는다).
            실패: 400 {"message":"선택지를 입력해 주세요."} · 403 {"message":"선택지를 보탤 수 없는 투표예요."}
                 409 {"message":"이미 있는 선택지예요."} · {"message":"선택지는 10개까지예요."} · {"message":"마감된 투표예요."}
            """)
    @PostMapping("/options")
    public ResponseEntity<PollResponse> addOption(
            @Parameter(description = "게시판 id", example = "2") @PathVariable Long boardId,
            @Parameter(description = "게시글 id", example = "120") @PathVariable Long postId,
            @RequestBody PollOptionAddRequest request) {
        return ResponseEntity.ok(postPollService.addOption(boardId, postId, request.getLabel()));
    }

    @Operation(summary = "투표 마감 (글쓴이만)", description = """
            ```
            PATCH /api/user/boards/2/posts/120/poll/close
            ```
            마감하면 더는 고르거나 바꿀 수 없다. 되돌리기 없음. 응답은 poll 과 같은 모양(closed=true).
            실패: 403 {"message":"투표를 만든 사람만 마감할 수 있어요."} · 409 {"message":"이미 마감된 투표예요."}
            """)
    @PatchMapping("/close")
    public ResponseEntity<PollResponse> close(
            @Parameter(description = "게시판 id", example = "2") @PathVariable Long boardId,
            @Parameter(description = "게시글 id", example = "120") @PathVariable Long postId) {
        return ResponseEntity.ok(postPollService.close(boardId, postId));
    }
}
