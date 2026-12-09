package com.back.admin.suggestion.dto;

import com.back.suggestion.dto.SuggestionAttachmentResponse;
import lombok.Getter;
import lombok.Setter;

import java.time.LocalDateTime;
import java.util.List;

/** 관리자 건의사항 상세 — 건의 본문 · 회원에게 보이는 답변 · 관리자끼리의 의견(회원에게 안 보임) */
@Getter
@Setter
public class AdminSuggestionDetailResponse {
    private Long suggestionId;
    private Long authorId;
    private String authorName;
    private String authorMemberType;
    private String audience;
    private String category;
    private String title;
    private String content;
    private String status;
    private String answer;
    private String answeredByName;   // 마지막으로 답변을 저장한 관리자
    private LocalDateTime answeredAt;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;
    private List<SuggestionNoteResponse> notes;
    private List<SuggestionAttachmentResponse> attachments;  // 회원이 붙인 첨부 (본문 이미지는 content 안에)
    private Boolean canDelete;                                // 관리 레벨 3 — 건의 삭제 버튼
    private Boolean canTransfer;                              // 관리 레벨 3 + 아직 답변 전 — 이관(재학생 ↔ 동문회) 버튼
    private Boolean canChangeStatus;                          // 아직 답변 전 — 진행 상태 변경 버튼 (답변하면 '답변 완료'로 굳는다)
}
