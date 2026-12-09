package com.back.admin.suggestion.dto;

import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class SuggestionStatusRequest {
    private String status;   // RECEIVED / IN_PROGRESS / ANSWERED / ON_HOLD
}
