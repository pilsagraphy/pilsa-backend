package com.back.admin.suggestion.dto;

import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class SuggestionTransferRequest {
    private String audience;   // 옮길 쪽 — STUDENT(재학생) · ALUMNI(동문회). 지금과 다른 쪽이어야 한다
}
