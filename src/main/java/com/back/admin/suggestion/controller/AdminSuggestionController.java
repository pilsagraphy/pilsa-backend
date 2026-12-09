package com.back.admin.suggestion.controller;

import com.back.admin.suggestion.dto.AdminSuggestionDetailResponse;
import com.back.admin.suggestion.dto.AdminSuggestionPageResponse;
import com.back.admin.suggestion.dto.SuggestionAnswerRequest;
import com.back.admin.suggestion.dto.SuggestionNoteResponse;
import com.back.admin.suggestion.dto.SuggestionStatusRequest;
import com.back.admin.suggestion.dto.SuggestionTransferRequest;
import com.back.suggestion.dto.SuggestionAudience;
import com.back.poll.dto.PollOptionAddRequest;
import com.back.poll.dto.PollRequest;
import com.back.poll.dto.PollResponse;
import com.back.poll.dto.PollVoteRequest;
import com.back.admin.suggestion.service.AdminSuggestionService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.core.io.FileSystemResource;
import org.springframework.core.io.Resource;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;

/**
 * 메뉴 관리 > 건의사항 관리 (PM 2026-12-09). 관리자는 레벨과 무관하게 자기 신분 쪽 건의만 본다 — 재학생 관리자는 재학생 건의, 동문회 관리자는 동문회 건의.
 */
@RestController
@RequiredArgsConstructor
@RequestMapping("/api/admin/suggestions")
@Tag(name = "관리자-메뉴 관리-건의사항 관리",
        description = "건의 목록·상세, 진행 상태 변경, 회원에게 보이는 답변, 관리자끼리의 의견(이미지·파일 첨부, 회원에게 안 보임)")
public class AdminSuggestionController {

    private final AdminSuggestionService service;

    @Operation(summary = "건의사항 목록 (관리자)", description = """
            이 관리자가 맡는 쪽(자기 신분 쪽, 레벨 3 도 같음) 건의만 나온다. 지운 건의는 나오지 않는다.

            ### 요청 예시
            ```
            GET /api/admin/suggestions?status=RECEIVED&audience=STUDENT&category=HOMEPAGE&keyword=달력&page=1&size=20
            ```
            모든 조건은 선택. keyword 는 제목·내용·작성자 이름.

            ### 응답 예시
            ```json
            {"totalPages":1,"totalCount":1,
             "statusCounts":{"RECEIVED":1,"IN_PROGRESS":0,"ANSWERED":4,"ON_HOLD":0},
             "audiences":["STUDENT"],
             "suggestions":[{"suggestionId":3,"audience":"STUDENT","category":"HOMEPAGE","title":"다크모드에서 달력 글씨가 안 보여요",
               "status":"RECEIVED","authorName":"홍길동","authorMemberType":"STUDENT","noteCount":2,"hasAnswer":false,
               "hasImage":true,"hasAttachment":false,
               "createdAt":"2026-12-09T21:10:00","updatedAt":"2026-12-09T21:10:00"}]}
            ```
            - noteCount: 의견란 의견 수 · hasImage · hasAttachment: 제목 뒤 이미지 · 클립 아이콘
            - statusCounts: 상태 필터만 뺀 같은 조건의 상태별 건수 (탭 숫자)
            - audiences: 이 관리자가 맡는 쪽 (자기 신분 하나)

            실패: 403 {"message":"동문회 건의는 볼 수 없어요."} (맡지 않는 쪽을 audience 로 고른 경우)
            """)
    @GetMapping
    public ResponseEntity<AdminSuggestionPageResponse> getList(
            @RequestParam(required = false) String audience,
            @RequestParam(required = false) String status,
            @RequestParam(required = false) String category,
            @RequestParam(required = false) String keyword,
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "20") int size) {
        return ResponseEntity.ok(service.getList(audience, status, category, keyword, page, size));
    }

    @Operation(summary = "건의사항 상세 (관리자)", description = """
            건의 본문(마크다운 — 본문 이미지·attachments 는 회원 파일 주소 /api/user/suggestions/files/{id}, 맡는 관리자도 열린다) + 회원에게 보이는 답변 + 관리자 의견(오래된 순).
            의견의 isMine 이 true 면 화면 오른쪽, 아니면 왼쪽. canDelete = 관리 레벨 3 (건의 삭제 버튼). canTransfer = 레벨 3 + 답변 전 (이관 버튼). canChangeStatus = 답변 전 (진행 상태 변경 버튼).

            ### 응답 예시
            ```json
            {"suggestionId":3,"authorId":42,"authorName":"홍길동","authorMemberType":"STUDENT",
             "audience":"STUDENT","category":"HOMEPAGE","title":"다크모드에서 달력 글씨가 안 보여요","content":"...",
             "status":"IN_PROGRESS","answer":null,"answeredByName":null,"answeredAt":null,
             "createdAt":"2026-12-09T21:10:00","updatedAt":"2026-12-09T22:00:00",
             "attachments":[{"attachmentId":22,"originName":"화면녹화.zip","fileSize":482113,"isImage":false,"url":"/api/user/suggestions/files/22"}],
             "canDelete":false,
             "canTransfer":false,
             "canChangeStatus":true,
             "notes":[{"noteId":7,"authorId":4,"authorName":"박건희","content":"재현됩니다. 스샷 첨부해요",
                       "createdAt":"2026-12-09T21:30:00","isMine":true,
                       "files":[{"fileId":11,"noteId":7,"fileName":"dark.png","fileSize":48211,"isImage":true,
                                 "url":"/api/admin/suggestions/files/11"}]}]}
            ```
            실패: 404 {"message":"존재하지 않는 건의사항입니다."} (없음 · 지움 · 맡지 않는 쪽)
            """)
    @GetMapping("/{suggestionId}")
    public ResponseEntity<AdminSuggestionDetailResponse> getDetail(
            @Parameter(description = "건의사항 id", example = "3") @PathVariable Long suggestionId) {
        return ResponseEntity.ok(service.getDetail(suggestionId));
    }

    @Operation(summary = "진행 상태 변경", description = """
            ```json
            {"status":"IN_PROGRESS"}
            ```
            RECEIVED(접수) · IN_PROGRESS(진행 중) · ON_HOLD(보류) 사이에서만 바꾼다. 응답은 상세와 같은 모양.
            ANSWERED(답변 완료)는 답변을 등록할 때만 되고, 답변이 달린 뒤에는 상태가 굳는다 (PM 2026-12-09).

            실패: 400 {"message":"'답변 완료'는 답변을 등록하면 바뀌어요."} · 409 {"message":"답변이 달린 건의는 진행 상태를 바꿀 수 없어요."}
            """)
    @PatchMapping("/{suggestionId}/status")
    public ResponseEntity<AdminSuggestionDetailResponse> changeStatus(
            @Parameter(description = "건의사항 id", example = "3") @PathVariable Long suggestionId,
            @RequestBody SuggestionStatusRequest request) {
        return ResponseEntity.ok(service.changeStatus(suggestionId, request.getStatus()));
    }

    @Operation(summary = "답변 등록 (회원에게 보임, 한 번만)", description = """
            ```json
            {"answer":"고쳤습니다. 알려 주셔서 고마워요!"}
            ```
            - 답변은 **한 번만** 등록하고 고칠 수 없다. 등록하면 상태는 ANSWERED(답변 완료) (PM 2026-12-09)
            - 작성자에게 SUGGESTION_ANSWER 알림. 작성자가 설정에서 끄거나 그 건의의 알림을 꺼 두었으면(notification_mutes targetType=suggestion) 보내지 않는다

            응답은 상세와 같은 모양. 실패: 400 {"message":"답변을 입력해 주세요."} · 409 {"message":"이미 답변한 건의예요. 답변은 고칠 수 없어요."}
            """)
    @PutMapping("/{suggestionId}/answer")
    public ResponseEntity<AdminSuggestionDetailResponse> saveAnswer(
            @Parameter(description = "건의사항 id", example = "3") @PathVariable Long suggestionId,
            @RequestBody SuggestionAnswerRequest request) {
        return ResponseEntity.ok(service.saveAnswer(suggestionId, request.getAnswer()));
    }

    @Operation(summary = "이관 — 재학생 ↔ 동문회 (관리 레벨 3)", description = """
            작성자가 건의 대상을 잘못 고른 경우 다른 쪽 운영진에게 넘긴다 (PM 2026-12-09).
            ```json
            {"audience":"ALUMNI"}
            ```
            - 레벨 3 도 자기 쪽 건의만 맡으므로 늘 '내 쪽 → 다른 쪽'. 옮긴 뒤에는 이 관리자에게 보이지 않는다
            - 답변이 달린 건의는 이관하지 않는다
            - 의견란에 '재학생 → 동문회로 이관했어요.' 가 남고, 받는 쪽 관리자에게 SUGGESTION_NEW 알림이 간다 (작성자에게는 안 감)

            응답: {"message":"동문회로 이관했습니다."}
            실패: 403 레벨 3 아님 · 400 {"message":"이미 동문회 건의예요."} · 404 없음/맡지 않는 쪽 ·
                 409 {"message":"답변이 달린 건의는 이관할 수 없어요."}
            """)
    @PatchMapping("/{suggestionId}/audience")
    public ResponseEntity<Map<String, String>> transfer(
            @Parameter(description = "건의사항 id", example = "3") @PathVariable Long suggestionId,
            @RequestBody SuggestionTransferRequest request) {
        service.transfer(suggestionId, request.getAudience());
        return ResponseEntity.ok(Map.of("message",
                SuggestionAudience.label(SuggestionAudience.parse(request.getAudience())) + "로 이관했습니다."));
    }

    @Operation(summary = "건의사항 삭제 (관리 레벨 3, 소프트)", description = """
            회원은 등록한 건의를 고치거나 지울 수 없고, 지우기는 관리 레벨 3 만 한다 (PM 2026-12-09). 레벨 3 도 자기가 맡는 쪽(자기 신분) 건의만.
            ```
            PATCH /api/admin/suggestions/3/delete
            ```
            응답: {"message":"건의사항을 삭제했습니다."} — 회원 목록·상세 · 관리 화면 · 파일 조회에서 모두 사라진다. 작성자에게 알리지 않는다.
            실패: 403 {"message":"건의사항 삭제는 관리 레벨 3 만 할 수 있어요."} · 404 없음 · 이미 지움 · 맡지 않는 쪽
            """)
    @PatchMapping("/{suggestionId}/delete")
    public ResponseEntity<Map<String, String>> delete(
            @Parameter(description = "건의사항 id", example = "3") @PathVariable Long suggestionId) {
        service.delete(suggestionId);
        return ResponseEntity.ok(Map.of("message", "건의사항을 삭제했습니다."));
    }

    @Operation(summary = "의견란에 의견 남기기 (이미지·파일 첨부, 고치기·지우기 없음)", description = """
            multipart/form-data — `content`(선택, 3000자) + `files`(선택, 여러 개, 한 번에 10개까지). 둘 중 하나는 있어야 한다.
            확장자는 게시판 첨부와 같은 정책(policy_settings.upload_image_extensions · upload_file_extensions).
            **회원에게는 보이지 않는다.** 남긴 의견은 고치거나 지울 수 없다 (PM 2026-12-09). 응답은 저장된 의견 한 건(상세의 notes 원소와 같은 모양).

            실패: 400 {"message":"의견을 쓰거나 파일을 붙여 주세요."} · {"message":"허용되지 않는 파일 형식입니다. (a.exe)"}
                 413 요청 크기 초과 (spring.servlet.multipart 한도)
            """)
    @PostMapping(value = "/{suggestionId}/notes", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<SuggestionNoteResponse> addNote(
            @Parameter(description = "건의사항 id", example = "3") @PathVariable Long suggestionId,
            @RequestParam(value = "content", required = false) String content,
            @RequestParam(value = "files", required = false) List<MultipartFile> files) {
        return ResponseEntity.status(HttpStatus.CREATED).body(service.addNote(suggestionId, content, files));
    }

    @Operation(summary = "의견란에 투표 올리기", description = """
            JSON. 글 없는 의견 한 건 + 투표를 만든다 (PM 2026-12-09). 응답은 저장된 의견 한 건(notes 원소와 같은 모양, poll 포함).
            ```json
            {"question":"이번 건 답변 방향","options":["수용","보류","반려"],"allowMultiple":false,"isAnonymous":false,"allowAddOption":false}
            ```
            - question 100자, options 2~10개(각 100자, 중복 불가)
            - allowMultiple: 여러 개 고르기 / isAnonymous: 익명 / allowAddOption: 투표하는 사람도 선택지를 보탬 (기본 모두 false)
            - 그 건의를 맡는 관리자가 투표하고(마감 전까지 바꿀 수 있음), 마감은 올린 사람만. 결과는 마감 전에도 보인다
            - 투표 의견도 고치거나 지울 수 없다

            실패: 400 {"message":"선택지를 2개 이상 넣어 주세요."} · 404 {"message":"존재하지 않는 건의사항입니다."}
            """)
    @PostMapping("/{suggestionId}/notes/poll")
    public ResponseEntity<SuggestionNoteResponse> addPollNote(
            @Parameter(description = "건의사항 id", example = "3") @PathVariable Long suggestionId,
            @RequestBody PollRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(service.addPollNote(suggestionId, request));
    }

    @Operation(summary = "의견란 투표하기 · 바꾸기 · 거두기", description = """
            ```json
            {"optionIds":[21]}
            ```
            하나만 고르기 투표는 1개까지. 빈 목록이면 내 표를 거둔다. 마감 전까지 언제든 바꿀 수 있다.
            응답은 notes[].poll 과 같은 모양:
            ```json
            {"pollId":9,"question":"이번 건 답변 방향","allowMultiple":false,"isAnonymous":false,"closed":false,"closedAt":null,
             "voterCount":2,"myOptionIds":[21],"canClose":true,
             "options":[{"optionId":21,"label":"수용","voteCount":2,"voters":["김운영","박회장"]},
                        {"optionId":22,"label":"보류","voteCount":0,"voters":[]}]}
            ```
            실패: 400 {"message":"하나만 고를 수 있는 투표예요."} · 404 {"message":"투표를 찾을 수 없어요."} · 409 {"message":"마감된 투표예요."}
            """)
    @PutMapping("/{suggestionId}/notes/{noteId}/poll/vote")
    public ResponseEntity<PollResponse> voteNotePoll(
            @Parameter(description = "건의사항 id", example = "3") @PathVariable Long suggestionId,
            @Parameter(description = "투표 의견 id", example = "41") @PathVariable Long noteId,
            @RequestBody PollVoteRequest request) {
        return ResponseEntity.ok(service.voteNotePoll(suggestionId, noteId, request.getOptionIds()));
    }

    @Operation(summary = "의견란 투표 선택지 보태기", description = """
            올린 사람이 '선택지 추가 허용'을 켠 투표에서, 그 건의를 맡는 관리자 누구나. 마감 전, 전체 10개까지 (PM 2026-12-10).
            ```json
            {"label":"부분 수용"}
            ```
            응답은 notes[].poll 과 같은 모양. 자동으로 투표되지는 않는다.
            실패: 403 {"message":"선택지를 보탤 수 없는 투표예요."} · 409 {"message":"이미 있는 선택지예요."} · {"message":"선택지는 10개까지예요."}
            """)
    @PostMapping("/{suggestionId}/notes/{noteId}/poll/options")
    public ResponseEntity<PollResponse> addNotePollOption(
            @Parameter(description = "건의사항 id", example = "3") @PathVariable Long suggestionId,
            @Parameter(description = "투표 의견 id", example = "41") @PathVariable Long noteId,
            @RequestBody PollOptionAddRequest request) {
        return ResponseEntity.ok(service.addNotePollOption(suggestionId, noteId, request.getLabel()));
    }

    @Operation(summary = "의견란 투표 마감 (올린 사람만)", description = """
            마감하면 더는 고르거나 바꿀 수 없다. 되돌리기 없음. 응답은 poll 과 같은 모양(closed=true).
            실패: 403 {"message":"투표를 만든 사람만 마감할 수 있어요."} · 409 {"message":"이미 마감된 투표예요."}
            """)
    @PatchMapping("/{suggestionId}/notes/{noteId}/poll/close")
    public ResponseEntity<PollResponse> closeNotePoll(
            @Parameter(description = "건의사항 id", example = "3") @PathVariable Long suggestionId,
            @Parameter(description = "투표 의견 id", example = "41") @PathVariable Long noteId) {
        return ResponseEntity.ok(service.closeNotePoll(suggestionId, noteId));
    }

    @Operation(summary = "의견 첨부 조회/다운로드 (관리자 전용)", description = """
            상세 응답 files[].url 이 가리키는 주소. 그 건의를 맡는 관리자만 열린다 — 그 밖은 전부 404.
            이미지는 inline, 그 외는 attachment(원본 파일명). img 태그는 헤더를 못 붙이므로 게시판 첨부처럼 fetch → blob URL 로 그린다.
            """)
    @GetMapping("/files/{fileId}")
    public ResponseEntity<Resource> download(
            @Parameter(description = "파일 id", example = "11") @PathVariable Long fileId) {
        AdminSuggestionService.FileDownload download = service.download(fileId);
        ContentDisposition disposition = (download.inline() ? ContentDisposition.inline() : ContentDisposition.attachment())
                .filename(download.fileName(), StandardCharsets.UTF_8)
                .build();
        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType(download.contentType()))
                .contentLength(download.fileSize())
                .header(HttpHeaders.CONTENT_DISPOSITION, disposition.toString())
                .header("X-Content-Type-Options", "nosniff")
                .header(HttpHeaders.CACHE_CONTROL, "private, max-age=3600")
                .body(new FileSystemResource(download.file()));
    }
}
