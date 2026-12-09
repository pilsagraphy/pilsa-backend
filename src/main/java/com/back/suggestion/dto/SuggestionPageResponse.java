package com.back.suggestion.dto;

import lombok.AllArgsConstructor;
import lombok.Getter;

import java.util.List;

@Getter
@AllArgsConstructor
public class SuggestionPageResponse {
    private int totalPages;
    private int totalCount;
    private List<SuggestionListItem> suggestions;
}
