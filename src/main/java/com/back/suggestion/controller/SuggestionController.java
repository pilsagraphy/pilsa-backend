package com.back.suggestion.controller;

import com.back.suggestion.dto.SuggestionDetailResponse;
import com.back.suggestion.dto.SuggestionFileUploadResponse;
import com.back.suggestion.dto.SuggestionPageResponse;
import com.back.suggestion.dto.SuggestionSaveRequest;
import com.back.suggestion.service.SuggestionAttachmentService;
import com.back.suggestion.service.SuggestionService;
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
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.nio.charset.StandardCharsets;

/**
 * 건의사항 (ABOUT PILSA > 건의사항, PM 2026-12-09). 로그인한 회원 누구나 쓰고, 자기 건의와 답변만 본다.
 * 등록한 건의는 고치거나 지울 수 없다. 관리(상태·답변·관리자 의견·삭제)는 /api/admin/suggestions.
 */
@RestController
@RequiredArgsConstructor
@RequestMapping("/api/user/suggestions")
@Tag(name = "건의사항", description = "회원의 건의사항 작성·내 건의 목록·상세(답변 포함). 관리자 의견은 회원에게 보이지 않는다")
public class SuggestionController {

    private final SuggestionService suggestionService;
    private final SuggestionAttachmentService attachmentService;

    @Operation(summary = "내 건의사항 목록", description = """
            내가 쓴 건의만, 최신순. 작성자 기준이라 신분이 바뀌어도(재학생 → 동문회) 내 건의는 전부 나온다.

            ### 요청 예시
            ```
            GET /api/user/suggestions?category=HOMEPAGE&keyword=달력&page=1&size=10
            ```
            category · keyword 는 선택. keyword 는 제목 · 내용.

            ### 응답 예시
            ```json
            {"totalPages":1,"totalCount":2,"suggestions":[
              {"suggestionId":3,"audience":"STUDENT","category":"HOMEPAGE","title":"다크모드에서 달력 글씨가 안 보여요",
               "status":"ANSWERED","hasAnswer":true,"hasImage":true,"hasAttachment":false,
               "createdAt":"2026-12-09T21:10:00","answeredAt":"2026-12-10T09:00:00"}]}
            ```
            - status: RECEIVED(접수) · IN_PROGRESS(진행 중) · ANSWERED(답변 완료) · ON_HOLD(보류)
            - category: OPERATION(운영) · PARTY(개총/종총) · MT · MEETING(정기모임) · STUDY(제작스터디) · CURATION(큐레이션) · INSTAGRAM(인스타) · HOMEPAGE(홈페이지) · ETC(기타)
            - hasImage · hasAttachment: 게시판 목록처럼 제목 뒤 이미지 · 클립 아이콘
            """)
    @GetMapping
    public ResponseEntity<SuggestionPageResponse> getMine(
            @RequestParam(required = false) String category,
            @RequestParam(required = false) String keyword,
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "10") int size) {
        return ResponseEntity.ok(suggestionService.getMine(category, keyword, page, size));
    }

    @Operation(summary = "건의사항 상세", description = """
            작성자 본인과, 그 건의를 맡는 관리자(건의 쪽과 같은 신분의 관리자, 레벨 무관)만 열린다. 그 밖은 404.
            관리자 의견은 들어 있지 않다 — 회원에게 보이는 것은 answer(최종 답변)뿐이다.

            ### 응답 예시
            ```json
            {"suggestionId":3,"audience":"STUDENT","category":"HOMEPAGE","title":"다크모드에서 달력 글씨가 안 보여요",
             "content":"설정에서 다크모드를 켜면...\\n\\n![dark.png](/api/user/suggestions/files/21)",
             "attachments":[{"attachmentId":22,"originName":"화면녹화.zip","fileSize":482113,"isImage":false,
                             "url":"/api/user/suggestions/files/22"}],
             "status":"ANSWERED","answer":"고쳤습니다. 알려 주셔서 고마워요!","answeredAt":"2026-12-10T09:00:00",
             "createdAt":"2026-12-09T21:10:00","updatedAt":"2026-12-10T09:00:00",
             "isMine":true,"canManage":false}
            ```
            - content: 게시판 본문과 같은 마크다운. 본문 이미지는 /api/user/suggestions/files/{id} (인증 필요 → fetch · blob)
            - attachments: 첨부파일 목록 (본문 이미지는 빠진다)
            - isMine: 답변 알림 끄기(종) 버튼을 보일지
            - canManage: 이 건의를 맡는 관리자 — '관리자 페이지로' 버튼

            실패: 404 {"message":"존재하지 않는 건의사항입니다."}
            """)
    @GetMapping("/{suggestionId}")
    public ResponseEntity<SuggestionDetailResponse> getDetail(
            @Parameter(description = "건의사항 id", example = "3") @PathVariable Long suggestionId) {
        return ResponseEntity.ok(suggestionService.getDetail(suggestionId));
    }

    @Operation(summary = "건의사항 작성 (등록 뒤 수정·삭제 불가)", description = """
            ### 요청 예시
            ```json
            {"audience":"STUDENT","category":"HOMEPAGE","title":"다크모드에서 달력 글씨가 안 보여요",
             "content":"설정에서 다크모드를 켜면...\\n\\n![dark.png](/api/user/suggestions/files/21)",
             "attachmentIds":[21,22]}
            ```
            - audience: STUDENT(재학생 건의) / ALUMNI(동문회 건의). 화면 기본값은 본인 신분, 다른 쪽도 고를 수 있다
            - 제목 100자, 내용(마크다운) 20000자까지
            - attachmentIds: POST /api/user/suggestions/files 로 먼저 올린 파일. 본문에 남은 이미지 주소는 서버도 찾아 붙인다
            - **등록하면 고치거나 지울 수 없다** (지우기는 관리 레벨 3 만)

            등록되면 그 쪽을 맡는 관리자에게 SUGGESTION_NEW 알림이 간다 (같은 신분의 관리자 — 레벨 3 도 자기 신분 쪽만, 작성자 본인 제외).

            응답: 201 + 상세와 같은 모양
            실패: 400 {"message":"분류를 골라 주세요. ..."} · {"message":"제목을 입력해 주세요."} 등
            """)
    @PostMapping
    public ResponseEntity<SuggestionDetailResponse> create(@RequestBody SuggestionSaveRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(suggestionService.create(request));
    }

    @Operation(summary = "건의 본문 이미지 · 첨부 선업로드", description = """
            게시판 선업로드(POST /api/user/boards/{boardId}/files)와 같다. multipart/form-data — `file`(1개, 필수) + `usage`(선택).
            - usage: inline(본문 이미지) / attachment(첨부 목록). 생략하면 이미지는 inline, 그 외는 attachment
            - 확장자는 게시판과 같은 정책(policy_settings.upload_image_extensions · upload_file_extensions)
            - 건의에 붙지 않은 파일은 pending_upload_purge_hours(기본 24시간) 뒤 새벽 배치가 지운다

            ### 응답 예시
            ```json
            {"attachmentId":21,"url":"/api/user/suggestions/files/21","originName":"dark.png","fileSize":48211,
             "isImage":true,"usageType":"inline","markdown":"![dark.png](/api/user/suggestions/files/21)"}
            ```
            실패: 400 {"message":"허용되지 않는 파일 형식입니다."} · 413 크기 초과
            """)
    @PostMapping(value = "/files", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<SuggestionFileUploadResponse> upload(
            @RequestParam("file") MultipartFile file,
            @RequestParam(value = "usage", required = false) String usage) {
        return ResponseEntity.status(HttpStatus.CREATED).body(attachmentService.upload(file, usage));
    }

    @Operation(summary = "건의 본문 이미지 · 첨부 조회/내려받기", description = """
            본문 이미지 주소와 attachments[].url 이 가리키는 곳. 그 건의를 볼 수 있는 사람(작성자 본인 · 맡는 관리자)만,
            아직 건의에 붙지 않은 파일은 올린 본인만 열린다. 그 밖은 전부 404.
            이미지는 inline, 그 외는 attachment(원본 파일명). img 태그는 헤더를 못 붙이므로 fetch → blob URL 로 그린다.
            """)
    @GetMapping("/files/{attachmentId}")
    public ResponseEntity<Resource> download(
            @Parameter(description = "파일 id", example = "21") @PathVariable Long attachmentId) {
        SuggestionAttachmentService.Download download = attachmentService.download(attachmentId);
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
