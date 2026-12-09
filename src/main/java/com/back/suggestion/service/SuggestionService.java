package com.back.suggestion.service;

import com.back.admin.common.AdminServiceSupport;
import com.back.global.exception.BaseException;
import com.back.global.security.AuthUtils;
import com.back.global.util.PageUtils;
import com.back.mypage.notification.dto.NotificationType;
import com.back.mypage.notification.service.NotificationPublisher;
import com.back.suggestion.dto.SuggestionAudience;
import com.back.suggestion.dto.SuggestionCategory;
import com.back.suggestion.dto.SuggestionDetailResponse;
import com.back.suggestion.dto.SuggestionListItem;
import com.back.suggestion.dto.SuggestionPageResponse;
import com.back.suggestion.dto.SuggestionRow;
import com.back.suggestion.dto.SuggestionSaveRequest;
import com.back.suggestion.mapper.SuggestionMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

/**
 * 건의사항 — 회원 화면 (PM 2026-12-09).
 *
 *  - 회원은 <b>자기 건의만</b> 본다 — 작성자 기준이라 신분이 바뀌어도(재학생 → 동문회) 내 건의는 전부 보인다.
 *    남의 건의는 목록에도 없고, 주소를 알아도 404 다(있는지조차 알려 주지 않는다).
 *    예외는 그 건의를 맡는 관리자 — 공유 링크를 운영진 단톡방에 올려도 열리게.
 *  - 관리자 의견(suggestion_notes)은 회원 API 어디에도 나가지 않는다. 회원에게 보이는 것은 최종 답변(answer)뿐.
 *  - 본문은 게시판 글과 같은 마크다운 + 본문 이미지 · 첨부 (SuggestionAttachmentService).
 *  - <b>등록 뒤에는 고치거나 지울 수 없다</b> (PM 2026-12-09). 지우기는 관리 레벨 3 만 (AdminSuggestionService.delete).
 *  - 새 건의는 그 쪽을 맡는 관리자에게 알린다 (SUGGESTION_NEW) — 같은 신분의 관리자, 레벨 3 도 자기 신분 쪽만, 작성자 본인 제외.
 */
@Slf4j
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class SuggestionService {

    static final int TITLE_MAX = 100;
    static final int CONTENT_MAX = 20000;   // 마크다운(이미지 주소 · 서식 포함) 기준 — 게시판 본문처럼 넉넉히
    private static final int NOTIFICATION_TITLE_MAX = 100;
    private static final int NOTIFICATION_PREVIEW_MAX = 120;

    private final SuggestionMapper suggestionMapper;
    private final SuggestionAttachmentService attachmentService;
    private final NotificationPublisher notificationPublisher;

    public SuggestionPageResponse getMine(String category, String keyword, int page, int size) {
        Long userId = AuthUtils.currentUserId();
        String categoryFilter = category == null || category.isBlank() ? null : SuggestionCategory.parse(category).name();
        String like = AdminServiceSupport.escapeLike(keyword == null ? null : keyword.trim());
        int safeSize = PageUtils.clampSize(size);
        List<SuggestionListItem> items = suggestionMapper.findMine(userId, categoryFilter, like,
                safeSize, PageUtils.offset(page, safeSize));
        int total = suggestionMapper.countMine(userId, categoryFilter, like);
        int totalPages = (int) Math.ceil(total / (double) safeSize);
        return new SuggestionPageResponse(totalPages, total, items);
    }

    public SuggestionDetailResponse getDetail(Long suggestionId) {
        Long userId = AuthUtils.currentUserId();
        SuggestionRow row = findLive(suggestionId);
        boolean mine = userId.equals(row.getUserId());
        boolean manage = SuggestionAudience.canManage(row.getAudience(), AuthUtils.memberType(), AuthUtils.adminLevel());
        if (!mine && !manage) {
            throw notFound();
        }
        return SuggestionDetailResponse.of(row, attachmentService.attachmentsOf(suggestionId), mine, manage);
    }

    @Transactional
    public SuggestionDetailResponse create(SuggestionSaveRequest request) {
        Long userId = AuthUtils.currentUserId();
        SuggestionRow row = new SuggestionRow();
        row.setUserId(userId);
        row.setAudience(SuggestionAudience.parse(request.getAudience()));
        row.setCategory(SuggestionCategory.parse(request.getCategory()).name());
        row.setTitle(requireText(request.getTitle(), "제목", TITLE_MAX));
        row.setContent(requireText(request.getContent(), "내용", CONTENT_MAX));
        suggestionMapper.insertSuggestion(row);
        attachmentService.linkToSuggestion(row.getSuggestionId(), request.getAttachmentIds(), row.getContent());
        log.info("건의사항 등록 - suggestionId: {}, userId: {}, audience: {}, category: {}",
                row.getSuggestionId(), userId, row.getAudience(), row.getCategory());

        notifyAdmins(row);
        return getDetail(row.getSuggestionId());
    }

    // ---------------------------------------------------------------- 내부

    /**
     * 새 건의 알림 — 그 쪽을 맡는 관리자에게 (작성자 본인 제외). 실패는 삼킨다: 알림 때문에 건의 등록이 되돌려지면 안 된다.
     * 제목 "[재학생 · 운영] 건의 제목", 본문은 내용 앞부분(마크다운 기호 · 이미지 주소는 빼고).
     */
    private void notifyAdmins(SuggestionRow row) {
        try {
            String title = truncate("[" + SuggestionAudience.label(row.getAudience()) + " · "
                    + SuggestionCategory.valueOf(row.getCategory()).label() + "] " + row.getTitle(), NOTIFICATION_TITLE_MAX);
            String preview = plainPreview(row.getContent());
            String message = preview.isEmpty() ? "새 건의가 들어왔어요." : truncate(preview, NOTIFICATION_PREVIEW_MAX);
            for (Long adminId : suggestionMapper.findAdminIdsByAudience(row.getAudience())) {
                if (adminId.equals(row.getUserId())) continue;
                notificationPublisher.publish(adminId, NotificationType.SUGGESTION_NEW,
                        "admin_suggestion", row.getSuggestionId(), null, title, message);
            }
        } catch (Exception e) {
            log.warn("새 건의사항 알림 발행 실패 - suggestionId: {}, {}", row.getSuggestionId(), e.getMessage());
        }
    }

    /** 알림 미리보기용 — 이미지 · 링크 주소 · HTML 태그 · 마크다운 기호를 걷어 낸 한 줄 */
    static String plainPreview(String markdown) {
        if (markdown == null) return "";
        return markdown
                .replaceAll("!\\[[^\\]]*\\]\\([^)]*\\)", " ")
                .replaceAll("\\[([^\\]]*)\\]\\([^)]*\\)", "$1")
                .replaceAll("<[^>]+>", " ")
                .replaceAll("[#>*_~`|]", "")
                .replaceAll("\\s+", " ")
                .trim();
    }

    private SuggestionRow findLive(Long suggestionId) {
        SuggestionRow row = suggestionId == null ? null : suggestionMapper.findById(suggestionId);
        if (row == null || !"normal".equals(row.getState())) {
            throw notFound();
        }
        return row;
    }

    static String requireText(String value, String name, int max) {
        String v = value == null ? "" : value.trim();
        if (v.isEmpty()) {
            throw new BaseException(name + "을 입력해 주세요.", HttpStatus.BAD_REQUEST);
        }
        if (v.length() > max) {
            throw new BaseException(name + "은 " + max + "자까지 쓸 수 있어요.", HttpStatus.BAD_REQUEST);
        }
        return v;
    }

    private static String truncate(String value, int max) {
        if (value == null) return null;
        return value.length() <= max ? value : value.substring(0, max - 1) + "…";
    }

    private static BaseException notFound() {
        return new BaseException("존재하지 않는 건의사항입니다.", HttpStatus.NOT_FOUND);
    }
}
