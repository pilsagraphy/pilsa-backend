package com.back.admin.reminder.mapper;

import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.time.LocalDate;

/** 관리자 할 일 알림 배치용 조회 */
@Mapper
public interface AdminReminderMapper {

    /** 살아 있는 이 주의 문장 중 가장 늦게 끝나는 날 (없으면 null) */
    LocalDate findLastQuoteEndDate();

    /** 살아 있는 재학생 수 — 졸업생 확인 알림 문구용 */
    int countActiveStudents();

    /** since 이후 같은 할 일 알림(ADMIN_TASK · targetType)을 이미 보냈는가 — 재시작·재실행 중복 방지 */
    boolean existsTaskSentSince(@Param("targetType") String targetType, @Param("since") LocalDate since);
}
