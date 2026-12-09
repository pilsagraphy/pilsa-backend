package com.back.suggestion.service;

import com.back.global.exception.BaseException;
import com.back.global.security.AuthUtils;
import com.back.global.util.FileStorageUtil;
import com.back.suggestion.dto.SuggestionAttachmentResponse;
import com.back.suggestion.dto.SuggestionAttachmentRow;
import com.back.suggestion.dto.SuggestionAudience;
import com.back.suggestion.dto.SuggestionFileUploadResponse;
import com.back.suggestion.mapper.SuggestionAttachmentMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.CollectionUtils;
import org.springframework.web.multipart.MultipartFile;

import java.io.File;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 건의 본문 이미지 · 첨부파일 (PM 2026-12-09 "게시글 본문과 동일하게"). 게시판 AttachmentService 와 같은 흐름이다:
 *  ① 선업로드 — 본문 이미지는 고른 즉시, 첨부는 보내기 직전에 올린다. 아직 건의가 없으니 suggestion_id 는 NULL
 *  ② 연결 — 건의 저장 때 attachmentIds ∪ 본문 마크다운의 /api/user/suggestions/files/{id} 를 그 건의에 붙인다
 *  ③ 정리 — 끝내 연결되지 않은 파일은 보존시간(pending_upload_purge_hours, 게시판과 같은 값) 뒤 새벽 배치가 지운다
 * 건의는 등록 뒤 고칠 수 없으므로(PM 2026-12-09) 게시판의 '수정 때 빠진 이미지 정리'는 없다.
 * 조회는 그 건의를 볼 수 있는 사람(작성자 본인 · 그 쪽을 맡는 관리자)만 — 그 밖은 전부 404.
 */
@Slf4j
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class SuggestionAttachmentService {

    public static final String USAGE_INLINE = "inline";
    public static final String USAGE_ATTACHMENT = "attachment";
    private static final Pattern INLINE_FILE_URL = Pattern.compile("/api/user/suggestions/files/(\\d{1,18})");

    private final SuggestionAttachmentMapper attachmentMapper;
    private final SuggestionFiles suggestionFiles;
    private final FileStorageUtil fileStorageUtil;

    @Transactional
    public SuggestionFileUploadResponse upload(MultipartFile file, String usage) {
        if (file == null || file.isEmpty()) {
            throw new BaseException("업로드할 파일이 없습니다.", HttpStatus.BAD_REQUEST);
        }
        String name = SuggestionFiles.originName(file);
        String ext = SuggestionFiles.extensionOf(name);
        boolean image = suggestionFiles.imageExtensions().contains(ext);
        if (!image && !suggestionFiles.fileExtensions().contains(ext)) {
            throw new BaseException("허용되지 않는 파일 형식입니다.", HttpStatus.BAD_REQUEST);
        }
        String usageType = resolveUsage(usage, image);
        Long uploaderId = AuthUtils.currentUserId();

        // 건의 번호를 아직 모르므로 올린 사람 폴더에 둔다 (관리자 의견 파일은 uploads/suggestion/{suggestionId}).
        // 정적 서빙(/uploads/**)은 막혀 있어 아래 인증형 조회로만 열린다
        String savedPath = fileStorageUtil.save(file, "uploads/suggestion/user-" + uploaderId);
        SuggestionAttachmentRow row = new SuggestionAttachmentRow();
        row.setUploaderId(uploaderId);
        row.setUsageType(usageType);
        row.setFileName(name);
        row.setFileUrl(savedPath);
        row.setContentType(SuggestionFiles.contentType(file, image, ext));
        row.setFileSize(file.getSize());
        row.setIsImage(image);
        attachmentMapper.insertPending(row);
        log.info("건의 파일 선업로드 - attachmentId: {}, uploaderId: {}, usage: {}, name: {}",
                row.getAttachmentId(), uploaderId, usageType, name);
        return new SuggestionFileUploadResponse(row.getAttachmentId(), name, file.getSize(), image, usageType);
    }

    /** 새 건의에 내 선업로드 파일을 붙인다 (남의 id · 이미 붙은 id · 없는 id 는 조용히 건너뛴다 — 건의 등록 자체는 살린다) */
    @Transactional
    public void linkToSuggestion(Long suggestionId, List<Long> attachmentIds, String content) {
        Set<Long> targets = new LinkedHashSet<>();
        if (!CollectionUtils.isEmpty(attachmentIds)) {
            attachmentIds.stream().filter(Objects::nonNull).forEach(targets::add);
        }
        targets.addAll(inlineIds(content));
        if (targets.isEmpty()) {
            return;
        }
        int linked = attachmentMapper.linkToSuggestion(suggestionId, new ArrayList<>(targets), AuthUtils.currentUserId());
        if (linked < targets.size()) {
            log.info("건의 파일 연결 - 요청 {}건 중 {}건 연결 (suggestionId: {})", targets.size(), linked, suggestionId);
        }
    }

    /** 상세의 첨부파일 목록 (본문 이미지는 본문에 있으니 빼고) */
    public List<SuggestionAttachmentResponse> attachmentsOf(Long suggestionId) {
        return attachmentMapper.findAttachments(suggestionId);
    }

    /**
     * 조회·내려받기. 아직 건의에 붙지 않은 파일은 올린 본인만(쓰는 중 미리보기), 붙은 파일은 그 건의를 볼 수 있는 사람만.
     * 지운 건의의 파일도 404 — 있는지조차 알려 주지 않는다.
     */
    public Download download(Long attachmentId) {
        SuggestionAttachmentRow row = attachmentId == null ? null : attachmentMapper.findRow(attachmentId);
        if (row == null || !"normal".equals(row.getState())) {
            throw notFound();
        }
        Long me = AuthUtils.currentUserId();
        if (row.getSuggestionId() == null) {
            if (!me.equals(row.getUploaderId())) {
                throw notFound();
            }
        } else {
            boolean mine = me.equals(row.getSuggestionUserId());
            boolean manage = SuggestionAudience.canManage(row.getAudience(), AuthUtils.memberType(), AuthUtils.adminLevel());
            if (!"normal".equals(row.getSuggestionState()) || (!mine && !manage)) {
                throw notFound();
            }
        }
        File file = fileStorageUtil.load(row.getFileUrl());
        if (file == null) {
            log.warn("DB에는 있으나 디스크에 없는 건의 파일 - attachmentId: {}, path: {}", attachmentId, row.getFileUrl());
            throw notFound();
        }
        String contentType = SuggestionFiles.servedContentType(row.getContentType());
        return new Download(file, row.getFileName(), contentType, file.length(), SuggestionFiles.inline(contentType));
    }

    public record Download(File file, String fileName, String contentType, long fileSize, boolean inline) {
    }

    /**
     * 연결되지 않은 채 보존시간이 지난 선업로드를 지운다 (행 → 커밋 뒤 물리 파일). 게시판 선업로드 정리와 같은 규칙 —
     * 건의에 속한 적이 없어 증적 가치가 없으므로 소프트삭제 대전제의 예외다.
     * DELETE 가 suggestion_id IS NULL 을 다시 확인하므로, 그 사이 연결된 행과 그 파일은 지우지 않는다.
     */
    @Transactional
    public int purgeExpiredPending(int hours) {
        List<SuggestionAttachmentRow> expired = attachmentMapper.findExpiredPending(hours);
        if (CollectionUtils.isEmpty(expired)) {
            return 0;
        }
        List<Long> ids = expired.stream().map(SuggestionAttachmentRow::getAttachmentId).toList();
        int deleted = attachmentMapper.deletePendingByIds(ids);
        Set<Long> survived = deleted == ids.size() ? Set.of() : new LinkedHashSet<>(attachmentMapper.findExistingIds(ids));
        fileStorageUtil.deleteAfterCommit(expired.stream()
                .filter(row -> !survived.contains(row.getAttachmentId()))
                .map(SuggestionAttachmentRow::getFileUrl)
                .toList());
        return deleted;
    }

    /** 보존시간(시간) — 게시판 선업로드와 같은 policy_settings.pending_upload_purge_hours */
    public int purgeHours(int defaultHours) {
        try {
            return Integer.parseInt(attachmentMapper.findPolicySetting("pending_upload_purge_hours"));
        } catch (Exception e) {
            return defaultHours;
        }
    }

    private static List<Long> inlineIds(String content) {
        if (content == null || content.isBlank()) {
            return List.of();
        }
        List<Long> ids = new ArrayList<>();
        Matcher matcher = INLINE_FILE_URL.matcher(content);
        while (matcher.find()) {
            try {
                ids.add(Long.parseLong(matcher.group(1)));
            } catch (NumberFormatException ignored) {
                // 자릿수 제한 덕에 사실상 없다 — 본문 파싱이 등록을 막지 않게
            }
        }
        return ids;
    }

    private static String resolveUsage(String usage, boolean image) {
        if (usage == null || usage.isBlank()) {
            return image ? USAGE_INLINE : USAGE_ATTACHMENT;
        }
        String normalized = usage.trim().toLowerCase(Locale.ROOT);
        if (USAGE_INLINE.equals(normalized)) {
            if (!image) {
                throw new BaseException("본문에 넣을 수 있는 것은 이미지 파일뿐입니다.", HttpStatus.BAD_REQUEST);
            }
            return USAGE_INLINE;
        }
        if (USAGE_ATTACHMENT.equals(normalized)) {
            return USAGE_ATTACHMENT;
        }
        throw new BaseException("usage 는 inline 또는 attachment 만 쓸 수 있습니다.", HttpStatus.BAD_REQUEST);
    }

    private static BaseException notFound() {
        return new BaseException("존재하지 않는 파일입니다.", HttpStatus.NOT_FOUND);
    }
}
