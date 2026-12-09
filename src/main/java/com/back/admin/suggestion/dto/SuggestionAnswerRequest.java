package com.back.admin.suggestion.dto;

import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class SuggestionAnswerRequest {
    private String answer;   // 회원에게 보이는 답변 (필수, 5000자). 등록하면 상태는 늘 '답변 완료', 그 뒤로는 고칠 수 없다 (PM 2026-12-09)
}
