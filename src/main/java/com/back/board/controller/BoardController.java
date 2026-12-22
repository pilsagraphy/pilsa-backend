package com.back.board.controller;

import com.back.board.dto.*;
import com.back.board.service.BoardService;
import jakarta.validation.Valid;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

/**
 * 게시판 통합 컨트롤러.
 *
 * 경로에 신분(stu/alu)을 두지 않는다 — 게시판 접근 권한은 boards.read_scope / write_level
 * 데이터로 판정하며, 관리자가 런타임에 만든 게시판도 같은 경로로 동작한다.
 * 예) GET /api/user/boards/2/posts → 자유게시판 전체 조회
 */
@Slf4j
@RestController
@RequiredArgsConstructor
@RequestMapping("/api/user/boards/{boardId}")
@Tag(name = "게시판(글·댓글)", description = "게시판 통합 API. boardId 로 게시판 구분(기본: 1=공지사항, 2=자유게시판, 3=정보게시판). 관리자가 추가한 게시판도 동일 경로 사용")
public class BoardController {

    private final BoardService boardService;

    // boardId 경로변수 공통 설명 (모든 엔드포인트에서 재사용)
    private static final String BOARD_ID_DESC = "게시판 ID (기본 1=공지사항, 2=자유게시판, 3=정보게시판. /api/user/boards 로 목록 조회)";

    @Operation(summary = "카테고리 목록 조회",
            description = """
                    공통게시판 페이지에서 카테고리 필터 탭·글쓰기 폼의 카테고리 선택 UI를 그릴 때 호출합니다.
                    요청 파라미터는 없으며, 관리자에게만 '중요'(code=PINNED) 카테고리가 포함되어 내려갑니다.

                    ### 요청 예시
                    ```
                    GET /api/user/boards/2/categories
                    ```

                    ### 응답 예시
                    ```json
                    [
                      {"categoryId": 4, "name": "일상", "code": "DAILY", "notifiable": false},
                      {"categoryId": 5, "name": "질문", "code": "QUESTION", "notifiable": false}
                    ]
                    ```
                    ※ code=PINNED 카테고리는 관리자(admin_level≥1)에게만 포함 — 선택 시 상단 고정 글로 등록됩니다.
                    ※ notifiable=true 면 관리자가 그 카테고리로 글을 올릴 때 알림(notifyTarget)을 고를 수 있습니다 —
                      '중요'는 늘 true, 그 밖에는 categories.allow_notify=1 인 카테고리(예: 동문회 공지 '회보').
                    """)
    @GetMapping("/categories")
    public ResponseEntity<List<CategoryResponse>> getCategories(
            @Parameter(description = BOARD_ID_DESC, example = "2") @PathVariable Long boardId) {
        log.info("게시판 카테고리 목록 조회 요청 - boardId: {}", boardId);
        List<CategoryResponse> responses = boardService.getCategoryList(boardId);
        return ResponseEntity.ok(responses);
    }

    @Operation(summary = "상단 N개 조회",
            description = """
                    메인 화면의 게시판 요약 영역에서 상단 글을 프론트가 요청한 개수(num)만큼 조회할 때 호출합니다.
                    중요표시(is_pinned) 글이 우선 정렬되고 그다음 최신순이며, state=normal 글만 내려갑니다.

                    ### 요청 예시
                    ```
                    GET /api/user/boards/1/posts/top/5    → 5건
                    GET /api/user/boards/1/posts/top/3    → 3건
                    ```

                    ### 응답 예시
                    ```json
                    [
                      {"postId": 140, "title": "중요 공지", "isPinned": true},
                      {"postId": 139, "title": "최근 글", "isPinned": false}
                    ]
                    ```

                    실패: 400 {"message":"조회 개수는 1 이상 50 이하여야 합니다."}
                    """)
    @GetMapping("/posts/top/{num}")
    public ResponseEntity<List<BoardTopPostResponse>> getTopPosts(
            @Parameter(description = BOARD_ID_DESC, example = "1") @PathVariable Long boardId,
            @Parameter(description = "가져올 글 개수 (1~50)", example = "5") @PathVariable int num) {
        log.info("메인 화면용 상단 {}개 조회 요청 - boardId: {}", num, boardId);
        List<BoardTopPostResponse> responses = boardService.getTopPosts(boardId, num);
        return ResponseEntity.ok(responses);
    }

    @Operation(summary = "게시글 전체 조회 (페이징/검색/정렬)",
            description = """
                    공통게시판 페이지 진입·페이지 이동·검색·카테고리 필터 변경 시마다 호출하는 글 목록 API입니다.
                    categoryId(카테고리 필터), keyword(제목·내용 검색), sort(created=최신순, viewCount=조회순),
                    readScope(공개 범위 필터)를 지원합니다.

                    ### 요청 예시
                    ```
                    GET /api/user/boards/2/posts?page=1&size=10&categoryId=4&keyword=검색어&sort=created&readScope=STUDENT
                    ```

                    ### 응답 예시
                    ```json
                    {
                      "totalPages": 3, "totalCount": 27,
                      "posts": [
                        {"postId": 171, "title": "제목", "authorName": "홍길동", "likeCount": 2,
                         "viewCount": 15, "commentCount": 4, "categoryName": "일상", "isPinned": false,
                         "isAnonymous": false, "hasAttachment": true, "hasImage": false, "readScope": "MEMBER", "created": "2026-08-14T10:12:30"}
                      ]
                    }
                    ```
                    ※ isAnonymous=true 인 글은 authorName 이 서버에서 "익명"으로 마스킹되어 내려갑니다.
                    ※ 목록에는 created(작성일)만 내려가고, updated(수정일)는 상세 조회에서만 내려갑니다.
                    ※ readScope: 글의 공개 범위 — MEMBER(전체 공개) / STUDENT(재학생 전용) / ALUMNI(동문회 전용).
                      목록에는 **내가 볼 수 있는 글만** 내려갑니다(관리자·작성자 본인은 범위와 무관하게 열람).
                      게시판 목록 API 의 allowPostScope=true 인 게시판에서만 MEMBER 가 아닌 값이 나옵니다.

                    실패: 400 {"message":"공개 범위 값이 올바르지 않습니다. (MEMBER=전체 / STUDENT=재학생 / ALUMNI=동문회)"}
                    """)
    @GetMapping("/posts")
    public ResponseEntity<BoardPageResponse> getAllPosts(
            @Parameter(description = BOARD_ID_DESC, example = "2") @PathVariable Long boardId,
            @Parameter(description = "페이지 번호 (1부터 시작)", example = "1")
            @RequestParam(value = "page", defaultValue = "1") int page,
            @Parameter(description = "한 페이지당 글 개수", example = "10")
            @RequestParam(value = "size", defaultValue = "10") int size,
            @Parameter(description = "카테고리 필터 (선택). 공지사항은 미사용", example = "4")
            @RequestParam(value = "categoryId", required = false) Long categoryId,
            @Parameter(description = "검색어 (제목·내용, 선택)", example = "정기모임")
            @RequestParam(value = "keyword", required = false) String keyword,
            @Parameter(description = "정렬 기준: created(최신순, 기본값), viewCount(조회순)", example = "created")
            @RequestParam(value = "sort", defaultValue = "created") String sort,
            @Parameter(description = "공개 범위 필터 (선택): MEMBER(전체 공개 글) / STUDENT(재학생 전용 글) / ALUMNI(동문회 전용 글). "
                    + "미입력 시 내가 볼 수 있는 글 전부", example = "STUDENT")
            @RequestParam(value = "readScope", required = false) String readScope) {
        log.info("게시글 목록 조회 요청 - boardId: {}, page: {}, size: {}, categoryId: {}, keyword: {}, sort: {}, readScope: {}",
                boardId, page, size, categoryId, keyword, sort, readScope);
        BoardPageResponse response = boardService.getPostList(boardId, page, size, categoryId, keyword, sort, readScope);
        log.info("게시글 조회 성공 - 현재 페이지 데이터 개수: {}", response.getPosts().size());
        return ResponseEntity.ok(response);
    }

    @Operation(summary = "게시글 단일 상세 조회",
            description = """
                    목록에서 글 제목을 눌러 상세 페이지로 진입할 때 호출합니다. 조회수가 1 증가하며(자기 글 포함),
                    첨부파일·좋아요·댓글 개수와 이전글/다음글(제목·카테고리·작성일)을 반환합니다.
                    댓글 본문은 내려가지 않습니다 — 별도 API(GET .../posts/{postId}/comments)로 조회합니다.

                    ### 요청 예시
                    ```
                    GET /api/user/boards/2/posts/171
                    ```

                    ### 응답 예시
                    ```json
                    {
                      "postId": 171, "boardId": 2, "title": "제목", "content": "본문",
                      "userId": 85, "authorName": "홍길동", "categoryName": "일상",
                      "isAnonymous": false, "isPinned": false, "readScope": "MEMBER",
                      "viewCount": 15, "likeCount": 2, "isLiked": true,
                      "commentCount": 3,
                      "created": "2026-08-14T10:12:30", "updated": "2026-08-14T11:02:11",
                      "prevPost": {"postId": 159, "title": "이전 글 제목", "categoryName": "질문", "created": "2026-08-13T09:20:00"},
                      "nextPost": {"postId": 172, "title": "다음 글 제목", "categoryName": "일상", "created": "2026-08-14T15:40:00"},
                      "attachments": [{"attachmentId": 18, "originName": "파일.pdf", "fileUrl": "/api/user/files/18", "fileSize": 12345}],
                      "attachmentCount": 1,
                      "poll": {"pollId": 5, "question": "다음 정기모임 날짜", "allowMultiple": false, "isAnonymous": false,
                               "allowAddOption": false, "canAddOption": false,
                               "closed": false, "closedAt": null, "voterCount": 3, "myOptionIds": [12], "canClose": true,
                               "options": [{"optionId": 12, "label": "금요일 저녁", "voteCount": 2, "voters": ["김재학", "박건희"]},
                                           {"optionId": 13, "label": "토요일 오후", "voteCount": 1, "voters": ["이동문"]}]},
                      "pollLocked": true
                    }
                    ```
                    ※ poll: 투표가 없으면 null. 결과는 마감 전에도 보인다. voters 는 공개 투표만(익명이면 null).
                      canClose = 글쓴이 + 마감 전. pollLocked = 표가 있어 글 수정에서 투표를 고칠 수 없음 (PM 2026-12-09)
                    ※ 익명글: authorName="익명", userId=null (관리자·작성자 본인 제외)
                    ※ prevPost/nextPost: **목록 정렬과 무관하게 작성일 순**으로 이 글의 바로 앞뒤 글입니다 —
                      prevPost=이 글보다 먼저 쓰인 글, nextPost=나중에 쓰인 글. 첫 글이면 prevPost, 마지막 글이면 nextPost 가 null.
                      상단 고정(중요) 글도 작성일 자리에 그대로 섞여 나오므로 목록에 보이는 순서와는 다를 수 있습니다.
                    ※ 상세에서만 created(작성일)와 updated(수정일)가 함께 내려갑니다.
                    ※ readScope 상 볼 수 없는 글(예: 재학생이 동문회 전용 글 조회)은 404 입니다 — 글의 존재를 알리지 않습니다.
                    ※ attachments 에는 **본문에 삽입된 이미지가 포함되지 않습니다** — 본문에 이미 보이는 이미지가
                      첨부 목록에 중복 노출되지 않게 서버가 걸러냅니다(첨부 목록용 파일만).
                    ※ attachments 의 fileUrl 은 인증형 조회 API 주소(/api/user/files/{id})입니다 — fetch 에
                      Authorization 헤더를 붙여 blob 으로 표시/다운로드하세요(정적 /uploads 첨부 서빙은 폐지됨).
                    """)
    @GetMapping("/posts/{postId}")
    public ResponseEntity<BoardDetailResponse> getPostDetail(
            @Parameter(description = BOARD_ID_DESC, example = "2") @PathVariable Long boardId,
            @Parameter(description = "게시글 ID", example = "140") @PathVariable Long postId) {
        log.info("게시글 상세 조회 요청 - boardId: {}, postId: {}", boardId, postId);
        BoardDetailResponse response = boardService.getPostDetail(boardId, postId);
        return ResponseEntity.ok(response);
    }

    @Operation(summary = "댓글 상태 조회",
            description = """
                    알림·신고 링크(#comment-{id})로 들어왔는데 그 댓글이 목록에 없을 때, 왜 없는지 알려 주기 위한 조회.
                    회원 댓글 목록은 공개(normal) 댓글만 주므로, 지워졌거나 가려진 댓글은 이 API 로만 상태를 알 수 있다.

                    ### 응답 예시
                    ```json
                    {"state": "deleted"}     // normal | blind | deleted
                    ```
                    실패: 404 {"message":"존재하지 않는 댓글입니다."}
                    """)
    @GetMapping("/comments/{commentId}/state")
    public ResponseEntity<java.util.Map<String, String>> getCommentState(
            @Parameter(description = BOARD_ID_DESC, example = "2") @PathVariable Long boardId,
            @Parameter(description = "댓글 ID", example = "327") @PathVariable Long commentId) {
        return ResponseEntity.ok(java.util.Map.of("state", boardService.getCommentState(boardId, commentId)));
    }

    @Operation(summary = "게시글 좋아요 토글",
            description = """
                    상세 페이지의 좋아요 버튼을 누를 때 호출합니다. 이미 눌렀으면 취소, 안 눌렀으면 추가됩니다.

                    ### 요청 예시
                    ```
                    PATCH /api/user/boards/2/posts/171/like    (본문 없음)
                    ```

                    ### 응답 예시
                    ```json
                    {"message": "좋아요 +1"}
                    ```
                    또는
                    ```json
                    {"message": "좋아요 취소"}
                    ```
                    """)
    @PatchMapping("/posts/{postId}/like")
    public ResponseEntity<BoardResponse> toggleLike(
            @Parameter(description = BOARD_ID_DESC, example = "2") @PathVariable Long boardId,
            @Parameter(description = "게시글 ID", example = "140") @PathVariable Long postId) {
        log.info("게시글 좋아요 토글 요청 - boardId: {}, postId: {}", boardId, postId);
        return ResponseEntity.ok(boardService.togglePostLike(boardId, postId));
    }

    @Operation(summary = "게시글 등록 (파일 업로드)",
            description = """
                    글쓰기 화면에서 등록 버튼을 누를 때 호출합니다(multipart/form-data).
                    content 는 **마크다운 문자열**로 받습니다(HTML 아님) — 에디터가 만든 마크다운을 그대로 전송하세요.
                    응답에 생성된 postId 가 포함되므로 프론트는 그 값으로 상세 페이지로 이동합니다.
                    상단 고정은 요청 필드가 아니라 카테고리 '중요'(code=PINNED) 선택으로 서버가 결정하며(관리자만),
                    isAnonymous(익명)는 익명 허용 게시판에서만 의미가 있습니다.

                    ### 요청 예시
                    ```
                    POST /api/user/boards/2/posts    (multipart/form-data)

                    title: 제목                      ← 필수, 200자 이내
                    content: ## 마크다운 본문         ← 필수, 마크다운 문자열
                    categoryId: 4
                    isAnonymous: false
                    readScope: STUDENT               ← 선택(기본 MEMBER). MEMBER=전체 공개 / STUDENT=재학생 전용 / ALUMNI=동문회 전용
                    attachmentIds: 31, 32            ← 선택, 에디터에서 선업로드한 파일 연결 (권장)
                    files: 자료.pdf, 사진.png         ← 선택, 이 요청에 함께 올리는 첨부(기존 방식, 계속 지원)
                    draftId: 7                       ← 선택, 임시저장에서 발행할 때만. 발행 성공 시 이 초안 자동 삭제 + 첨부 이관
                    poll.question: 다음 정기모임 날짜   ← 선택, 투표 (PM 2026-12-09). 100자
                    poll.options[0]: 금요일 저녁        ← 투표를 넣으면 2~10개, 각 100자, 중복 불가
                    poll.options[1]: 토요일 오후
                    poll.allowMultiple: false          ← 여러 개 고르기 (기본 false)
                    poll.isAnonymous: false            ← 익명 투표 (기본 false = 고른 사람 이름이 보임)
                    poll.allowAddOption: false         ← 선택지 추가 허용 (기본 false). 켜면 투표하는 사람도 .../poll/options 로 보탠다
                    ```
                    투표는 어느 게시판에서나 쓸 수 있다 (게시판별 설정 없음). 투표하기·마감은 .../posts/{postId}/poll/** 로.

                    ### 파일 두 가지 방식
                    | | 선업로드 `attachmentIds` | 발행 동시 업로드 `files` |
                    |---|---|---|
                    | 올리는 시점 | 에디터에서 파일을 고른 즉시(`POST .../files`) | 발행 요청과 함께 |
                    | 본문 이미지 | **가능** (즉시 url 을 받아 마크다운에 삽입) | 불가 |
                    | 용도 | 본문 이미지 + 첨부 | 첨부만 |

                    본문에 `/api/user/files/{id}` 가 남아 있으면 attachmentIds 에 빠뜨려도 서버가 본문을 훑어 함께 연결합니다.
                    연결되지 않은 선업로드 파일은 24시간 뒤 새벽 배치가 삭제합니다.

                    ### 응답 예시
                    ```json
                    {"message": "게시글이 성공적으로 등록되었습니다.", "postId": 185}
                    ```
                    ※ draftId 를 넣으면 발행과 같은 트랜잭션에서 그 초안의 첨부가 이 글로 이관되고 초안은 삭제됩니다.
                      없거나 남의/다른 게시판 초안이면 무시하고 발행은 성공합니다.

                    실패: 400 {"message":"제목은 필수입니다."}
                    실패: 400 {"message":"제목은 200자를 넘을 수 없습니다."}
                    실패: 400 {"message":"내용은 필수입니다."}
                    실패: 403 {"message":"이 게시판에 글을 등록할 권한이 없습니다."}
                    실패: 403 {"message":"내 신분과 다른 공개 범위는 선택할 수 없습니다."}

                    ※ readScope 는 allowPostScope=true 인 게시판에서만 적용됩니다(그 외 게시판은 값을 보내도 MEMBER 로 저장).
                      일반 회원은 MEMBER 또는 자기 신분(STUDENT/ALUMNI)만, 관리자는 셋 다 고를 수 있습니다.
                    """)
    @PostMapping(value = "/posts", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<BoardResponse> createPost(
            @Parameter(description = BOARD_ID_DESC, example = "2") @PathVariable Long boardId,
            @Valid @ModelAttribute BoardRequest request) {
        log.info("게시글 등록 요청 - boardId: {}, title: {}", boardId, request.getTitle());
        return ResponseEntity.ok(boardService.createPost(boardId, request));
    }

    // 선업로드 엔드포인트는 여기 두지 않는다 — 본문 이미지·첨부 공용 POST .../files 가 정본이다
    // (api_endpoints id 13, AttachmentController). PR #83 초안의 /posts/images·/posts/attachments 는 통합 시 흡수.

    @Operation(summary = "게시글 수정",
            description = """
                    상세 페이지의 수정 화면에서 저장할 때 호출합니다(multipart/form-data). 관리자 또는 작성자 본인만 가능합니다.
                    content 는 등록과 동일하게 **마크다운 문자열**로 받습니다(HTML 아님).
                    첨부는 증분 방식 — 삭제할 기존 첨부의 id 만 deleteAttachmentIds 로, 새로 추가할 파일만 files 로 보내고,
                    유지할 기존 첨부는 아무것도 보내지 않습니다.
                    응답은 message 만 반환합니다(postId 없음) — 수정 후 프론트가 상세 GET 을 다시 하므로 상세 객체는 내려가지 않습니다.

                    ### 요청 예시
                    ```
                    PUT /api/user/boards/2/posts/171    (multipart/form-data)

                    title: 수정 제목                    ← 필수, 200자 이내
                    content: ## 수정된 마크다운 본문     ← 필수, 마크다운 문자열
                    categoryId: 4
                    isAnonymous: false
                    readScope: MEMBER                   ← 선택. 안 보내면 기존 공개 범위 유지
                    deleteAttachmentIds: 18, 19         ← 삭제할 기존 첨부 id만
                    attachmentIds: 33                   ← 수정 중 새로 선업로드한 파일
                    files: 새파일.pdf                   ← 이 요청에 함께 올리는 첨부(기존 방식)
                    poll.question · poll.options[i] …   ← 투표를 바꿀 때만 (안 보내면 그대로)
                    removePoll: true                    ← 투표를 뺄 때만
                    ```
                    투표는 표가 하나라도 생기면 바꾸거나 뺄 수 없다 — 409 {"message":"투표가 시작돼서 투표 내용은 고치거나 뺄 수 없어요."}
                    관리자가 남의 글을 고쳐도 투표를 만든 사람은 글쓴이로 남는다(마감은 글쓴이만).

                    ### 본문 이미지 정리
                    수정 저장 시 **본문에서 지운 인라인 이미지는 서버가 함께 삭제**합니다(마크다운이 곧 기준).
                    첨부 목록의 파일은 이 규칙과 무관하며 deleteAttachmentIds 로만 지워집니다.

                    ### 응답 예시
                    ```json
                    {"message": "게시글이 성공적으로 수정되었습니다."}
                    ```

                    실패: 400 {"message":"제목은 필수입니다."} (등록과 동일한 검증 3종)
                    실패: 403 {"message":"수정 권한이 없습니다."}
                    실패: 404 {"message":"수정할 수 없는 게시글입니다."} (블라인드/삭제 글 — 작성자도 수정 불가)
                    """)
    @PutMapping(value = "/posts/{postId}", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<BoardResponse> updatePost(
            @Parameter(description = BOARD_ID_DESC, example = "2") @PathVariable Long boardId,
            @Parameter(description = "게시글 ID", example = "140") @PathVariable Long postId,
            @Valid @ModelAttribute BoardUpdateRequest request) {
        log.info("게시글 수정 요청 - boardId: {}, postId: {}", boardId, postId);
        return ResponseEntity.ok(boardService.updatePost(boardId, postId, request));
    }

    @Operation(summary = "게시글 삭제",
            description = """
                    상세 페이지에서 작성자 본인이 자기 글을 삭제할 때 호출합니다(소프트삭제).
                    관리자 조치(벌점·로그 연동)는 이 API 가 아니라 /api/admin/posts/{postId} 를 사용합니다.

                    ### 요청 예시
                    ```
                    PATCH /api/user/boards/2/posts/171/delete    (본문 없음)
                    ```

                    ### 응답 예시
                    ```json
                    {"message": "게시글이 성공적으로 삭제되었습니다."}
                    ```

                    실패: 403 {"message":"본인 글만 삭제할 수 있습니다. (관리자 조치는 관리자 게시글 관리에서)"}
                    실패: 404 {"message":"존재하지 않는 게시글입니다."} (타 게시판 글·블라인드 글)
                    """)
    @PatchMapping("/posts/{postId}/delete")
    public ResponseEntity<BoardResponse> deletePost(
            @Parameter(description = BOARD_ID_DESC, example = "2") @PathVariable Long boardId,
            @Parameter(description = "게시글 ID", example = "140") @PathVariable Long postId) {
        log.info("게시글 삭제 요청 - boardId: {}, postId: {}", boardId, postId);
        return ResponseEntity.ok(boardService.deletePost(boardId, postId));
    }

    @Operation(summary = "댓글 목록 조회",
            description = """
                    게시글 상세 페이지에서 본문과 별도로 댓글 영역을 그릴 때 호출합니다.
                    state=normal 댓글만 내려갑니다 — 블라인드·삭제된 댓글은 목록에 포함되지 않으며,
                    익명 댓글은 작성자가, 비밀댓글은 내용이 서버에서 마스킹되어 반환됩니다(마스킹은 전부 서버 책임).

                    ### 요청 예시
                    ```
                    GET /api/user/boards/2/posts/171/comments
                    ```

                    ### 응답 예시
                    ```json
                    [
                      {"commentId": 200, "parentCommentId": null, "content": "댓글", "authorName": "관리자", "userId": 84,
                       "isAnonymous": false, "isPrivate": false,
                       "created": "2026-08-14T10:30:00", "updated": null}
                    ]
                    ```
                    ※ 익명댓글: authorName="익명", userId=null (관리자·댓글작성자 제외)
                    ※ 비밀댓글: content="비밀댓글입니다." (관리자·댓글작성자·원글작성자 제외)
                    ※ 대댓글은 parentCommentId 로 표현 (무제한 깊이)
                    """)
    @GetMapping("/posts/{postId}/comments")
    public ResponseEntity<List<CommentDetailResponse>> getComments(
            @Parameter(description = BOARD_ID_DESC, example = "2") @PathVariable Long boardId,
            @Parameter(description = "게시글 ID", example = "140") @PathVariable Long postId) {
        log.info("댓글 목록 조회 요청 - boardId: {}, postId: {}", boardId, postId);
        return ResponseEntity.ok(boardService.getComments(boardId, postId));
    }

    @Operation(summary = "댓글/대댓글 등록",
            description = """
                    상세 페이지의 댓글 입력창에서 등록할 때 호출합니다.
                    parentCommentId 를 넣으면 그 댓글의 대댓글(답글)로 등록됩니다(무제한 깊이).
                    isAnonymous(자유게시판 익명)·isPrivate(정보게시판 비밀댓글)는 해당 옵션을 허용한 게시판에서만 의미가 있습니다.
                    등록되면 원글/부모 댓글 작성자에게 알림이 발행됩니다.

                    ### 요청 예시
                    ```json
                    {"content": "댓글 내용", "parentCommentId": null,
                     "isAnonymous": false, "isPrivate": false}
                    ```

                    ### 응답 예시
                    ```json
                    {"message": "댓글이 성공적으로 등록되었습니다."}
                    ```

                    실패: 400 {"message":"답글을 달 부모 댓글이 존재하지 않습니다."}
                    실패: 403 {"message":"이 게시판은 댓글을 사용하지 않습니다."}
                    """)
    @PostMapping("/posts/{postId}/comments")
    public ResponseEntity<CommentResponse> createComment(
            @Parameter(description = BOARD_ID_DESC, example = "2") @PathVariable Long boardId,
            @Parameter(description = "게시글 ID", example = "140") @PathVariable Long postId,
            @Valid @RequestBody CommentRequest request) {
        log.info("댓글 등록 요청 - boardId: {}, postId: {}", boardId, postId);
        return ResponseEntity.ok(boardService.createComment(boardId, postId, request));
    }

    @Operation(summary = "댓글 수정",
            description = """
                    댓글의 수정 버튼으로 내용을 고칠 때 호출합니다. 관리자 또는 작성자 본인만 가능합니다.

                    ### 요청 예시
                    ```json
                    {"content": "수정된 댓글", "isAnonymous": false, "isPrivate": false}
                    ```

                    ### 응답 예시
                    ```json
                    {"message": "댓글이 성공적으로 수정되었습니다."}
                    ```
                    """)
    @PutMapping("/posts/{postId}/comments/{commentId}")
    public ResponseEntity<CommentResponse> updateComment(
            @Parameter(description = BOARD_ID_DESC, example = "2") @PathVariable Long boardId,
            @Parameter(description = "게시글 ID", example = "140") @PathVariable Long postId,
            @Parameter(description = "댓글 ID", example = "189") @PathVariable Long commentId,
            @Valid @RequestBody CommentRequest request) {
        log.info("댓글 수정 요청 - boardId: {}, commentId: {}", boardId, commentId);
        return ResponseEntity.ok(boardService.updateComment(boardId, commentId, request));
    }

    @Operation(summary = "댓글 삭제",
            description = """
                    자기 댓글의 삭제 버튼을 누를 때 호출합니다(소프트삭제). 작성자 본인만 가능합니다.

                    ### 요청 예시
                    ```
                    PATCH /api/user/boards/2/posts/171/comments/200/delete    (본문 없음)
                    ```

                    ### 응답 예시
                    ```json
                    {"message": "댓글이 성공적으로 삭제되었습니다."}
                    ```

                    실패: 403 {"message":"본인 댓글만 삭제할 수 있습니다. (관리자 조치는 관리자 화면에서)"}
                    """)
    @PatchMapping("/posts/{postId}/comments/{commentId}/delete")
    public ResponseEntity<BoardResponse> deleteComment(
            @Parameter(description = BOARD_ID_DESC, example = "2") @PathVariable Long boardId,
            @Parameter(description = "게시글 ID", example = "140") @PathVariable Long postId,
            @Parameter(description = "댓글 ID", example = "189") @PathVariable Long commentId) {
        log.info("댓글 삭제 요청 - boardId: {}, commentId: {}", boardId, commentId);
        return ResponseEntity.ok(boardService.deleteComment(boardId, commentId));
    }
}
