package com.back.suggestion.service;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * 건의 선업로드 고아 파일 정리 — 게시판 선업로드 정리(PendingAttachmentPurgeScheduler)와 같은 04:50, 같은 보존시간.
 * 건의를 쓰다가 그만두면 어디에도 붙지 않은 본문 이미지 · 첨부가 남는다. 그것만 지운다 (건의에 붙은 파일은 대상이 아니다).
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class SuggestionAttachmentPurgeScheduler {

    private static final int DEFAULT_PURGE_HOURS = 24;

    private final SuggestionAttachmentService attachmentService;

    @Scheduled(cron = "0 50 4 * * *")
    public void purgePendingUploads() {
        int hours = attachmentService.purgeHours(DEFAULT_PURGE_HOURS);
        int purged = attachmentService.purgeExpiredPending(hours);
        if (purged > 0) {
            log.info("건의 선업로드 고아 파일 정리 배치 - {}시간 경과 {}건 삭제", hours, purged);
        }
    }
}
