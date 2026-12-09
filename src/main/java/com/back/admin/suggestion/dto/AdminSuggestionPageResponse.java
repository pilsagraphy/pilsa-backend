package com.back.admin.suggestion.dto;

import lombok.AllArgsConstructor;
import lombok.Getter;

import java.util.List;
import java.util.Map;

@Getter
@AllArgsConstructor
public class AdminSuggestionPageResponse {
    private int totalPages;
    private int totalCount;
    /** 상태 탭 숫자 — 상태 필터만 뺀 같은 조건의 상태별 건수 { RECEIVED: 3, IN_PROGRESS: 1, ANSWERED: 5, ON_HOLD: 0 } */
    private Map<String, Integer> statusCounts;
    /** 이 관리자가 맡는 쪽 — 자기 신분 하나(["STUDENT"] 또는 ["ALUMNI"], 레벨 무관). 화면 제목 옆 '재학생 건의' 표시용 */
    private List<String> audiences;
    private List<AdminSuggestionListItem> suggestions;
}
