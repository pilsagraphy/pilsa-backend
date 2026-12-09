package com.back.admin.suggestion.service;

import com.back.admin.common.AdminServiceSupport;
import com.back.admin.suggestion.dto.AdminSuggestionDetailResponse;
import com.back.admin.suggestion.dto.AdminSuggestionListItem;
import com.back.admin.suggestion.dto.AdminSuggestionPageResponse;
import com.back.admin.suggestion.dto.SuggestionFileResponse;
import com.back.admin.suggestion.dto.SuggestionFileRow;
import com.back.admin.suggestion.dto.SuggestionNoteResponse;
import com.back.admin.suggestion.dto.SuggestionNoteRow;
import com.back.admin.suggestion.mapper.AdminSuggestionMapper;
import com.back.global.exception.BaseException;
import com.back.global.security.AuthUtils;
import com.back.global.util.FileStorageUtil;
import com.back.global.util.PageUtils;
import com.back.mypage.notification.dto.NotificationType;
import com.back.mypage.notification.service.NotificationPreferenceService;
import com.back.mypage.notification.service.NotificationPublisher;
import com.back.poll.dto.PollRequest;
import com.back.poll.dto.PollResponse;
import com.back.poll.service.PollService;
import com.back.suggestion.dto.SuggestionAudience;
import com.back.suggestion.dto.SuggestionCategory;
import com.back.suggestion.dto.SuggestionRow;
import com.back.suggestion.dto.SuggestionStatus;
import com.back.suggestion.mapper.SuggestionMapper;
import com.back.suggestion.service.SuggestionAttachmentService;
import com.back.suggestion.service.SuggestionFiles;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.io.File;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * 메뉴 관리 > 건의사항 관리 (PM 2026-12-09).
 *
 * 맡는 범위는 관리 레벨과 무관하게 자기 신분 쪽 건의뿐이다 — 레벨 3 도 예외 없음 ({@link SuggestionAudience}).
 * 맡지 않는 건의는 목록에 없고, 상세·의견·파일 모두 404 다.
 *
 *  - 관리자 의견(suggestion_notes): 관리자끼리 논의하는 채팅. 이미지·파일을 붙일 수 있다. <b>회원에게는 나가지 않는다.</b>
 *    남기기만 하고 고치거나 지울 수 없다. 투표도 올릴 수 있다 — 그 건의를 맡는 관리자가 투표하고, 마감은 올린 사람만.
 *  - 답변(suggestions.answer): 회원에게 보이는 유일한 글. 처음 달릴 때 작성자에게 SUGGESTION_ANSWER 알림 (수정은 알리지 않는다).
 *  - 진행 상태: 관리자만 바꾼다. 답변 저장 때 같이 바꿀 수도 있다.
 *  - 삭제: 관리 레벨 3 만 (회원은 등록한 건의를 고치거나 지울 수 없다, PM 2026-12-09). 소프트삭제.
 */
@Slf4j
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class AdminSuggestionService {

    private static final int ANSWER_MAX = 5000;
    private static final int NOTE_MAX = 3000;
    private static final int FILES_PER_NOTE_MAX = 10;
    private static final int NOTIFICATION_MESSAGE_MAX = 500;

    // 건의 삭제는 관리 레벨 3 만 (PM 2026-12-09) — 회원은 등록한 건의를 고치거나 지울 수 없다
    private static final int DELETE_LEVEL = 3;
    /** 이관(재학생 ↔ 동문회)도 관리 레벨 3 만 (PM 2026-12-09) */
    private static final int TRANSFER_LEVEL = 3;
    private static final int NOTIFICATION_TITLE_MAX = 100;

    private final AdminSuggestionMapper adminMapper;
    private final SuggestionMapper suggestionMapper;
    private final NotificationPublisher notificationPublisher;
    private final NotificationPreferenceService preferenceService;
    private final FileStorageUtil fileStorageUtil;
    private final SuggestionFiles suggestionFiles;
    private final SuggestionAttachmentService attachmentService;
    private final PollService pollService;

    // ---------------------------------------------------------------- 목록·상세

    public AdminSuggestionPageResponse getList(String audience, String status, String category, String keyword,
                                               int page, int size) {
        List<String> managed = managedAudiences();
        List<String> audiences = managed;
        if (audience != null && !audience.isBlank()) {
            String picked = SuggestionAudience.parse(audience);
            if (!managed.contains(picked)) {
                throw new BaseException(SuggestionAudience.label(picked) + " 건의는 볼 수 없어요.", HttpStatus.FORBIDDEN);
            }
            audiences = List.of(picked);
        }
        String statusFilter = status == null || status.isBlank() ? null : SuggestionStatus.parse(status).name();
        String categoryFilter = category == null || category.isBlank() ? null : SuggestionCategory.parse(category).name();
        String like = AdminServiceSupport.escapeLike(keyword);

        int safeSize = PageUtils.clampSize(size);
        List<AdminSuggestionListItem> items = adminMapper.findList(audiences, statusFilter, categoryFilter, like,
                safeSize, PageUtils.offset(page, safeSize));
        int total = adminMapper.countList(audiences, statusFilter, categoryFilter, like);

        Map<String, Integer> counts = new LinkedHashMap<>();
        for (SuggestionStatus s : SuggestionStatus.values()) {
            counts.put(s.name(), 0);
        }
        for (Map<String, Object> row : adminMapper.countByStatus(audiences, categoryFilter, like)) {
            Object st = row.get("status");
            Object cnt = row.get("cnt");
            if (st != null && cnt instanceof Number n) {
                counts.put(String.valueOf(st), n.intValue());
            }
        }
        return new AdminSuggestionPageResponse((int) Math.ceil(total / (double) safeSize), total, counts, managed, items);
    }

    public AdminSuggestionDetailResponse getDetail(Long suggestionId) {
        SuggestionRow row = requireManaged(suggestionId);
        Long me = AuthUtils.currentUserId();

        List<SuggestionNoteResponse> notes = adminMapper.findNotes(suggestionId);
        Map<Long, SuggestionNoteResponse> byId = notes.stream()
                .collect(Collectors.toMap(SuggestionNoteResponse::getNoteId, Function.identity(), (a, b) -> a, LinkedHashMap::new));
        for (SuggestionFileResponse file : adminMapper.findFilesBySuggestion(suggestionId)) {
            SuggestionNoteResponse note = byId.get(file.getNoteId());
            if (note != null) note.getFiles().add(file);
        }
        notes.forEach(n -> n.setIsMine(me.equals(n.getAuthorId())));
        // 투표 의견 (PM 2026-12-09) — 한 번에 읽어 붙인다
        Map<Long, PollResponse> polls = pollService.findAll(PollService.TARGET_SUGGESTION_NOTE, List.copyOf(byId.keySet()), me);
        polls.forEach((noteId, poll) -> {
            SuggestionNoteResponse note = byId.get(noteId);
            if (note != null) note.setPoll(poll);
        });

        AdminSuggestionDetailResponse r = new AdminSuggestionDetailResponse();
        r.setSuggestionId(row.getSuggestionId());
        r.setAuthorId(row.getUserId());
        r.setAuthorName(row.getAuthorName());
        r.setAuthorMemberType(row.getAuthorMemberType());
        r.setAudience(row.getAudience());
        r.setCategory(row.getCategory());
        r.setTitle(row.getTitle());
        r.setContent(row.getContent());
        r.setStatus(row.getStatus());
        r.setAnswer(row.getAnswer());
        r.setAnsweredByName(row.getAnsweredByName());
        r.setAnsweredAt(row.getAnsweredAt());
        r.setCreatedAt(row.getCreatedAt());
        r.setUpdatedAt(row.getUpdatedAt());
        r.setNotes(notes);
        r.setAttachments(attachmentService.attachmentsOf(suggestionId));
        boolean answered = isAnswered(row);
        r.setCanDelete(AuthUtils.adminLevel() >= DELETE_LEVEL);
        r.setCanTransfer(!answered && AuthUtils.adminLevel() >= TRANSFER_LEVEL);
        r.setCanChangeStatus(!answered);
        return r;
    }

    /**
     * 건의 삭제 — 관리 레벨 3 만, 그것도 자기가 맡는 쪽 건의만 (PM 2026-12-09). 소프트삭제 + 누가 언제 지웠는지 기록.
     * 지운 건의는 회원 목록·상세·관리 화면·파일 조회에서 모두 사라진다. 작성자에게 알리지는 않는다.
     */
    @Transactional
    public void delete(Long suggestionId) {
        if (AuthUtils.adminLevel() < DELETE_LEVEL) {
            throw new BaseException("건의사항 삭제는 관리 레벨 3 만 할 수 있어요.", HttpStatus.FORBIDDEN);
        }
        requireManaged(suggestionId);
        Long me = AuthUtils.currentUserId();
        if (adminMapper.softDeleteSuggestion(suggestionId, me) == 0) {
            throw new BaseException("존재하지 않는 건의사항입니다.", HttpStatus.NOT_FOUND);
        }
        log.info("[관리자] 건의사항 삭제(소프트) - suggestionId: {}, adminId: {}", suggestionId, me);
    }

    /**
     * 이관 — 재학생 건의 ↔ 동문회 건의 (관리 레벨 3, PM 2026-12-09). 작성자가 대상을 잘못 고른 경우를 바로잡는다.
     * <ul>
     *   <li>레벨 3 도 자기 쪽 건의만 맡으므로 늘 '내 쪽 → 다른 쪽'이다. 옮기고 나면 이 관리자에게선 안 보인다</li>
     *   <li>답변이 달린 건의는 끝난 건이라 옮기지 않는다 (409)</li>
     *   <li>의견란에 '재학생 → 동문회로 이관했어요.' 한 줄을 남겨 받는 쪽이 경위를 안다</li>
     *   <li>받는 쪽 관리자에게 새 건의처럼 알린다 (SUGGESTION_NEW). 작성자에게는 알리지 않는다</li>
     * </ul>
     */
    @Transactional
    public void transfer(Long suggestionId, String audience) {
        if (AuthUtils.adminLevel() < TRANSFER_LEVEL) {
            throw new BaseException("건의사항 이관은 관리 레벨 3 만 할 수 있어요.", HttpStatus.FORBIDDEN);
        }
        SuggestionRow row = requireManaged(suggestionId);
        String to = SuggestionAudience.parse(audience);
        String from = row.getAudience();
        if (to.equals(from)) {
            throw new BaseException("이미 " + SuggestionAudience.label(to) + " 건의예요.", HttpStatus.BAD_REQUEST);
        }
        if (isAnswered(row)) {
            throw new BaseException("답변이 달린 건의는 이관할 수 없어요.", HttpStatus.CONFLICT);
        }
        if (adminMapper.updateAudience(suggestionId, from, to) == 0) {
            throw new BaseException("다른 관리자가 먼저 처리했어요. 새로고침해 주세요.", HttpStatus.CONFLICT);
        }
        Long me = AuthUtils.currentUserId();
        SuggestionNoteRow note = new SuggestionNoteRow();
        note.setSuggestionId(suggestionId);
        note.setUserId(me);
        note.setContent(SuggestionAudience.label(from) + " → " + SuggestionAudience.label(to) + "로 이관했어요.");
        adminMapper.insertNote(note);
        log.info("[관리자] 건의사항 이관 - suggestionId: {}, {} → {}, adminId: {}", suggestionId, from, to, me);
        notifyTransferred(row, to, me);
    }

    // ---------------------------------------------------------------- 상태·답변

    /**
     * 진행 상태 변경 — 접수 · 진행 중 · 보류 사이에서만. '답변 완료'는 답변을 등록할 때만 되고 (PM 2026-12-09
     * "답변하면 답변 완료인데"), 답변이 달린 뒤에는 상태가 굳는다.
     */
    @Transactional
    public AdminSuggestionDetailResponse changeStatus(Long suggestionId, String status) {
        SuggestionRow row = requireManaged(suggestionId);
        String next = SuggestionStatus.parse(status).name();
        if (SuggestionStatus.ANSWERED.name().equals(next)) {
            throw new BaseException("'답변 완료'는 답변을 등록하면 바뀌어요.", HttpStatus.BAD_REQUEST);
        }
        if (isAnswered(row)) {
            throw new BaseException("답변이 달린 건의는 진행 상태를 바꿀 수 없어요.", HttpStatus.CONFLICT);
        }
        if (!next.equals(row.getStatus())) {
            if (adminMapper.updateStatus(suggestionId, next) == 0) {
                throw new BaseException("다른 관리자가 먼저 답변했어요. 새로고침해 주세요.", HttpStatus.CONFLICT);
            }
            log.info("[관리자] 건의사항 상태 변경 - suggestionId: {}, {} → {}, adminId: {}",
                    suggestionId, row.getStatus(), next, AuthUtils.currentUserId());
        }
        return getDetail(suggestionId);
    }

    /**
     * 회원에게 보이는 답변 등록 — <b>한 번만</b>, 등록하면 상태는 '답변 완료' (PM 2026-12-09 "답변하면 관리자도 답변 수정 안 돼").
     * 작성자에게 알린다. 작성자가 설정에서 건의사항 답변 알림을 껐거나 그 건의의 알림만 껐으면(notification_mutes 'suggestion') 보내지 않는다.
     */
    @Transactional
    public AdminSuggestionDetailResponse saveAnswer(Long suggestionId, String answer) {
        SuggestionRow row = requireManaged(suggestionId);
        if (isAnswered(row)) {
            throw new BaseException("이미 답변한 건의예요. 답변은 고칠 수 없어요.", HttpStatus.CONFLICT);
        }
        String text = answer == null ? "" : answer.trim();
        if (text.isEmpty()) {
            throw new BaseException("답변을 입력해 주세요.", HttpStatus.BAD_REQUEST);
        }
        if (text.length() > ANSWER_MAX) {
            throw new BaseException("답변은 " + ANSWER_MAX + "자까지 쓸 수 있어요.", HttpStatus.BAD_REQUEST);
        }
        Long adminId = AuthUtils.currentUserId();
        if (adminMapper.updateAnswer(suggestionId, text, adminId) == 0) {
            throw new BaseException("다른 관리자가 먼저 답변했어요. 새로고침해 주세요.", HttpStatus.CONFLICT);
        }
        log.info("[관리자] 건의사항 답변 등록 - suggestionId: {}, adminId: {}", suggestionId, adminId);
        notifyAuthor(row, adminId);
        return getDetail(suggestionId);
    }

    // ---------------------------------------------------------------- 의견란 (관리자끼리) — 남기기만 하고 고치거나 지울 수 없다 (PM 2026-12-09)

    @Transactional
    public SuggestionNoteResponse addNote(Long suggestionId, String content, List<MultipartFile> files) {
        requireManaged(suggestionId);
        String text = content == null ? "" : content.trim();
        List<MultipartFile> uploads = files == null ? List.of()
                : files.stream().filter(f -> f != null && !f.isEmpty()).toList();
        if (text.isEmpty() && uploads.isEmpty()) {
            throw new BaseException("의견을 쓰거나 파일을 붙여 주세요.", HttpStatus.BAD_REQUEST);
        }
        if (text.length() > NOTE_MAX) {
            throw new BaseException("의견은 " + NOTE_MAX + "자까지 쓸 수 있어요.", HttpStatus.BAD_REQUEST);
        }
        if (uploads.size() > FILES_PER_NOTE_MAX) {
            throw new BaseException("파일은 한 번에 " + FILES_PER_NOTE_MAX + "개까지 붙일 수 있어요.", HttpStatus.BAD_REQUEST);
        }
        // 확장자는 저장 전에 전부 검사한다 — 몇 개 저장한 뒤에 실패하면 롤백 보상 삭제에 기대게 된다
        Set<String> imageExt = suggestionFiles.imageExtensions();
        Set<String> fileExt = suggestionFiles.fileExtensions();
        for (MultipartFile f : uploads) {
            String ext = SuggestionFiles.extensionOf(SuggestionFiles.originName(f));
            if (!imageExt.contains(ext) && !fileExt.contains(ext)) {
                throw new BaseException("허용되지 않는 파일 형식입니다. (" + SuggestionFiles.originName(f) + ")", HttpStatus.BAD_REQUEST);
            }
        }

        Long me = AuthUtils.currentUserId();
        SuggestionNoteRow note = new SuggestionNoteRow();
        note.setSuggestionId(suggestionId);
        note.setUserId(me);
        note.setContent(text.isEmpty() ? null : text);
        adminMapper.insertNote(note);

        for (MultipartFile f : uploads) {
            String name = SuggestionFiles.originName(f);
            String ext = SuggestionFiles.extensionOf(name);
            boolean image = imageExt.contains(ext);
            // 건의마다 폴더를 나눈다. 정적 서빙(/uploads/**)은 막혀 있어 관리자 전용 조회 API 로만 열린다
            String savedPath = fileStorageUtil.save(f, "uploads/suggestion/" + suggestionId);
            SuggestionFileRow row = new SuggestionFileRow();
            row.setNoteId(note.getNoteId());
            row.setSuggestionId(suggestionId);
            row.setFileName(name);
            row.setFileUrl(savedPath);
            row.setContentType(SuggestionFiles.contentType(f, image, ext));
            row.setFileSize(f.getSize());
            row.setIsImage(image);
            adminMapper.insertFile(row);
        }
        log.info("[관리자] 건의사항 의견 - suggestionId: {}, noteId: {}, adminId: {}, files: {}",
                suggestionId, note.getNoteId(), me, uploads.size());

        return getDetail(suggestionId).getNotes().stream()
                .filter(n -> n.getNoteId().equals(note.getNoteId()))
                .findFirst()
                .orElseThrow(() -> new BaseException("의견을 저장하지 못했습니다.", HttpStatus.INTERNAL_SERVER_ERROR));
    }

    // ---------------------------------------------------------------- 의견란 투표 (PM 2026-12-09)

    /** 투표 올리기 — 글 없는 의견 한 건 + 투표. 하나만/여러 개, 익명/공개는 올리는 사람이 정한다 */
    @Transactional
    public SuggestionNoteResponse addPollNote(Long suggestionId, PollRequest request) {
        requireManaged(suggestionId);
        PollRequest poll = pollService.normalize(request);
        if (poll == null) {
            throw new BaseException("투표 내용을 넣어 주세요.", HttpStatus.BAD_REQUEST);
        }
        Long me = AuthUtils.currentUserId();
        SuggestionNoteRow note = new SuggestionNoteRow();
        note.setSuggestionId(suggestionId);
        note.setUserId(me);
        note.setContent(null);
        adminMapper.insertNote(note);
        pollService.create(PollService.TARGET_SUGGESTION_NOTE, note.getNoteId(), me, poll);
        log.info("[관리자] 건의사항 의견 투표 - suggestionId: {}, noteId: {}, adminId: {}", suggestionId, note.getNoteId(), me);

        return getDetail(suggestionId).getNotes().stream()
                .filter(n -> n.getNoteId().equals(note.getNoteId()))
                .findFirst()
                .orElseThrow(() -> new BaseException("투표를 저장하지 못했습니다.", HttpStatus.INTERNAL_SERVER_ERROR));
    }

    /** 투표하기 · 바꾸기 · 거두기 — 그 건의를 맡는 관리자 누구나, 마감 전까지 */
    @Transactional
    public PollResponse voteNotePoll(Long suggestionId, Long noteId, List<Long> optionIds) {
        requireNoteInManaged(suggestionId, noteId);
        return pollService.vote(PollService.TARGET_SUGGESTION_NOTE, noteId, AuthUtils.currentUserId(), optionIds);
    }

    /** 선택지 보태기 — 올린 사람이 '선택지 추가 허용'을 켠 투표만, 그 건의를 맡는 관리자 누구나 */
    @Transactional
    public PollResponse addNotePollOption(Long suggestionId, Long noteId, String label) {
        requireNoteInManaged(suggestionId, noteId);
        return pollService.addOption(PollService.TARGET_SUGGESTION_NOTE, noteId, AuthUtils.currentUserId(), label);
    }

    /** 마감 — 투표를 올린 사람만 */
    @Transactional
    public PollResponse closeNotePoll(Long suggestionId, Long noteId) {
        requireNoteInManaged(suggestionId, noteId);
        return pollService.close(PollService.TARGET_SUGGESTION_NOTE, noteId, AuthUtils.currentUserId());
    }

    private void requireNoteInManaged(Long suggestionId, Long noteId) {
        requireManaged(suggestionId);
        if (noteId == null || adminMapper.countNoteInSuggestion(noteId, suggestionId) == 0) {
            throw new BaseException("투표를 찾을 수 없어요.", HttpStatus.NOT_FOUND);
        }
    }

    // ---------------------------------------------------------------- 파일 조회

    /** 의견 첨부 내려받기 — 그 건의를 맡는 관리자만. 지운 의견·지운 건의의 파일과 남의 쪽 파일은 전부 404 (있는지도 알려 주지 않는다) */
    public FileDownload download(Long fileId) {
        SuggestionFileRow row = adminMapper.findFileRow(fileId);
        if (row == null
                || !"normal".equals(row.getNoteState())
                || !"normal".equals(row.getSuggestionState())
                || !SuggestionAudience.canManage(row.getAudience(), AuthUtils.memberType(), AuthUtils.adminLevel())) {
            throw fileNotFound();
        }
        File file = fileStorageUtil.load(row.getFileUrl());
        if (file == null) {
            throw fileNotFound();
        }
        String contentType = SuggestionFiles.servedContentType(row.getContentType());
        return new FileDownload(file, row.getFileName(), contentType, file.length(), SuggestionFiles.inline(contentType));
    }

    public record FileDownload(File file, String fileName, String contentType, long fileSize, boolean inline) {
    }

    // ---------------------------------------------------------------- 내부

    private List<String> managedAudiences() {
        List<String> managed = SuggestionAudience.managedBy(AuthUtils.memberType(), AuthUtils.adminLevel());
        if (managed.isEmpty()) {
            throw new BaseException("건의사항을 관리할 권한이 없습니다.", HttpStatus.FORBIDDEN);
        }
        return managed;
    }

    private SuggestionRow requireManaged(Long suggestionId) {
        SuggestionRow row = suggestionId == null ? null : suggestionMapper.findById(suggestionId);
        if (row == null || !"normal".equals(row.getState())
                || !SuggestionAudience.canManage(row.getAudience(), AuthUtils.memberType(), AuthUtils.adminLevel())) {
            throw new BaseException("존재하지 않는 건의사항입니다.", HttpStatus.NOT_FOUND);
        }
        return row;
    }

    /** 첫 답변 알림 — 실패는 삼킨다(알림 때문에 답변 저장이 되돌려지면 안 된다). 관리자가 자기 건의에 답한 경우는 보내지 않는다 */
    private void notifyAuthor(SuggestionRow row, Long adminId) {
        Long authorId = row.getUserId();
        if (authorId == null || authorId.equals(adminId)) {
            return;
        }
        try {
            if (preferenceService.isMuted(authorId, "suggestion", row.getSuggestionId())) {
                log.debug("건의사항 답변 알림 생략 - 작성자가 이 건의 알림을 끔, suggestionId={}", row.getSuggestionId());
                return;
            }
            String message = row.getTitle().length() > NOTIFICATION_MESSAGE_MAX - 2
                    ? row.getTitle().substring(0, NOTIFICATION_MESSAGE_MAX - 3) + "…"
                    : row.getTitle();
            notificationPublisher.publish(authorId, NotificationType.SUGGESTION_ANSWER, "suggestion", row.getSuggestionId(), null,
                    NotificationType.SUGGESTION_ANSWER.defaultTitle(), "「" + message + "」");
        } catch (Exception e) {
            log.warn("건의사항 답변 알림 발행 실패 - suggestionId: {}, {}", row.getSuggestionId(), e.getMessage());
        }
    }

    private static boolean isAnswered(SuggestionRow row) {
        return row.getAnswer() != null && !row.getAnswer().isBlank();
    }

    /** 이관 알림 — 받는 쪽 관리자에게 (작성자 본인 · 옮긴 관리자 제외). 실패는 삼킨다: 알림 때문에 이관이 되돌려지면 안 된다 */
    private void notifyTransferred(SuggestionRow row, String to, Long adminId) {
        try {
            String title = "[" + SuggestionAudience.label(to) + " · "
                    + SuggestionCategory.valueOf(row.getCategory()).label() + "] " + row.getTitle();
            if (title.length() > NOTIFICATION_TITLE_MAX) {
                title = title.substring(0, NOTIFICATION_TITLE_MAX - 1) + "…";
            }
            String message = SuggestionAudience.label(row.getAudience()) + " 운영진이 이관한 건의예요.";
            for (Long id : suggestionMapper.findAdminIdsByAudience(to)) {
                if (id.equals(row.getUserId()) || id.equals(adminId)) continue;
                notificationPublisher.publish(id, NotificationType.SUGGESTION_NEW,
                        "admin_suggestion", row.getSuggestionId(), null, title, message);
            }
        } catch (Exception e) {
            log.warn("건의사항 이관 알림 발행 실패 - suggestionId: {}, {}", row.getSuggestionId(), e.getMessage());
        }
    }

    private static BaseException fileNotFound() {
        return new BaseException("존재하지 않는 파일입니다.", HttpStatus.NOT_FOUND);
    }
}
