package com.back.admin.reminder.service;

import com.back.admin.reminder.mapper.AdminReminderMapper;
import com.back.mypage.notification.dto.NotificationType;
import com.back.mypage.notification.mapper.NotificationMapper;
import com.back.mypage.notification.service.NotificationPublisher;
import com.back.stats.policy.mapper.StatsPolicyMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;
import java.util.Arrays;
import java.util.List;

/**
 * 관리 레벨 3 에게 운영 할 일을 알려 주는 배치 — 매일 10시(Asia/Seoul)에 깨어나 오늘 할 일만 보낸다 (PM 2026-11-29).
 *
 *  1. 졸업생 신분 변경 (학기 말, 기본 6/20 · 12/20) → 레벨 3 전원.
 *     신분(member_type)이 공지게시판·일정을 가르므로, 졸업생이 재학생으로 남으면 재학생 공지·일정 알림을 계속 받는다.
 *  2. 동아리 재등록 (학기 초, 기본 3/2 · 3/15 · 9/1 · 9/15) → 재학생 레벨 3.
 *  3. 이 주의 문장 소진 (마지막 문장이 끝나기 7일 전) → 레벨 3 전원 (재학생·동문회).
 *     끝나는 날이 늦춰지면(새 문장 등록) 그 날 기준으로 다시 센다. 이미 다 끝났는데 안 알렸으면 한 번 알린다.
 *
 * 날짜·일수는 policy_settings 에서 매번 읽는다 — `*_dates` 는 "MM-DD" 를 쉼표로 (정책 설정 화면에서 바꿀 수 있다).
 * 같은 할 일을 하루에 두 번 보내지 않는다 — 재시작·재실행에도 알림함 행으로 판정한다(상태를 따로 저장하지 않는다).
 * 알림은 알림함 + 푸시(ADMIN_TASK). 회원 설정 스위치는 없다 — 운영자가 놓치면 안 되는 일이라서.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class AdminReminderBatch {

    static final String GRADUATION_DATES = "graduation_check_dates";
    static final String REREGISTER_DATES = "reregister_reminder_dates";
    static final String QUOTE_DAYS_BEFORE = "quote_reminder_days_before";
    static final String DEFAULT_GRADUATION_DATES = "06-20,12-20";
    static final String DEFAULT_REREGISTER_DATES = "03-02,03-15,09-01,09-15";
    static final int DEFAULT_QUOTE_DAYS_BEFORE = 7;

    // 알림을 누르면 갈 화면 (target_type) — 경로 조립은 프론트 몫
    static final String TARGET_MEMBERS = "members";
    static final String TARGET_ADMIN_HOME = "admin";
    static final String TARGET_QUOTES = "quotes";

    private static final ZoneId SEOUL = ZoneId.of("Asia/Seoul");

    private final AdminReminderMapper mapper;
    private final StatsPolicyMapper policyMapper;
    private final NotificationMapper notificationMapper;
    private final NotificationPublisher publisher;

    @Scheduled(cron = "0 0 10 * * *", zone = "Asia/Seoul")
    public void run() {
        LocalDate today = LocalDate.now(SEOUL);
        // 하나가 실패해도 나머지는 보낸다
        try {
            remindGraduation(today);
        } catch (Exception e) {
            log.warn("졸업생 확인 알림 실패: {}", e.getMessage());
        }
        try {
            remindReregister(today);
        } catch (Exception e) {
            log.warn("재등록 알림 실패: {}", e.getMessage());
        }
        try {
            remindQuotes(today);
        } catch (Exception e) {
            log.warn("이 주의 문장 알림 실패: {}", e.getMessage());
        }
    }

    void remindGraduation(LocalDate today) {
        if (!isToday(today, setting(GRADUATION_DATES, DEFAULT_GRADUATION_DATES))) return;
        if (mapper.existsTaskSentSince(TARGET_MEMBERS, today)) return;
        int students = mapper.countActiveStudents();
        send(notificationMapper.findTopAdminIds(null), TARGET_MEMBERS,
                "졸업생 신분을 바꿔 주세요",
                "학기가 끝났어요. 이번 학기 졸업생을 확인해 회원 관리에서 신분을 동문회로 바꿔 주세요. "
                        + "졸업생이 재학생으로 남아 있으면 재학생 공지·일정 알림을 계속 받아요. (지금 재학생 " + students + "명)");
    }

    void remindReregister(LocalDate today) {
        if (!isToday(today, setting(REREGISTER_DATES, DEFAULT_REREGISTER_DATES))) return;
        if (mapper.existsTaskSentSince(TARGET_ADMIN_HOME, today)) return;
        send(notificationMapper.findTopAdminIds("STUDENT"), TARGET_ADMIN_HOME,
                "동아리 재등록을 잊지 마세요",
                "새 학기가 시작됐어요. 이번 학기 동아리 재등록 기한을 확인하고 늦지 않게 챙겨 주세요.");
    }

    void remindQuotes(LocalDate today) {
        LocalDate lastEnd = mapper.findLastQuoteEndDate();
        if (lastEnd == null) return; // 문장을 한 번도 안 올렸다 — 소진이라 할 것이 없다
        int daysBefore = intSetting(QUOTE_DAYS_BEFORE, DEFAULT_QUOTE_DAYS_BEFORE);
        long daysLeft = ChronoUnit.DAYS.between(today, lastEnd);
        if (daysLeft > daysBefore) return;
        // 이번 끝나는 날 기준으로 이미 알렸으면 그만 — 새 문장이 올라와 끝나는 날이 늦춰지면 기준도 같이 늦춰진다
        if (mapper.existsTaskSentSince(TARGET_QUOTES, lastEnd.minusDays(daysBefore))) return;
        String when = lastEnd.getMonthValue() + "월 " + lastEnd.getDayOfMonth() + "일";
        String message = daysLeft > 0
                ? "이 주의 문장이 " + when + "까지만 남았어요. 다음 문장을 올려 주세요."
                : daysLeft == 0
                ? "이 주의 문장이 오늘(" + when + ")로 끝나요. 다음 문장을 올려 주세요."
                : "이 주의 문장이 " + when + "에 끝나 지금은 메인에 보이지 않아요. 새 문장을 올려 주세요.";
        send(notificationMapper.findTopAdminIds(null), TARGET_QUOTES, "이 주의 문장을 올려 주세요", message);
    }

    private void send(List<Long> receivers, String targetType, String title, String message) {
        int sent = 0;
        for (Long receiverId : receivers) {
            try {
                publisher.publish(receiverId, NotificationType.ADMIN_TASK, targetType, null, null, title, message);
                sent++;
            } catch (Exception e) {
                log.warn("관리자 할 일 알림 실패 - receiverId={}, {}: {}", receiverId, targetType, e.getMessage());
            }
        }
        log.info("관리자 할 일 알림 - {} '{}' {}명 중 {}명", targetType, title, receivers.size(), sent);
    }

    /** "06-20,12-20" 중에 오늘(MM-DD)이 있는가 */
    static boolean isToday(LocalDate today, String dates) {
        String mmdd = String.format("%02d-%02d", today.getMonthValue(), today.getDayOfMonth());
        return Arrays.stream(dates.split(",")).map(String::trim).anyMatch(mmdd::equals);
    }

    private String setting(String code, String fallback) {
        String value = policyMapper.findPolicySetting(code);
        return value == null || value.isBlank() ? fallback : value.trim();
    }

    private int intSetting(String code, int fallback) {
        try {
            return Integer.parseInt(setting(code, String.valueOf(fallback)));
        } catch (NumberFormatException e) {
            return fallback;
        }
    }
}
