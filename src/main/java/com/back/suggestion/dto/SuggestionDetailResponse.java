package com.back.suggestion.dto;

import lombok.Getter;
import lombok.Setter;

import java.time.LocalDateTime;
import java.util.List;

/**
 * 회원 화면의 건의사항 상세. 관리자 의견은 들어 있지 않다(회원에게 보이지 않는 논의) — 최종 답변(answer)만.
 * 작성자 본인과, 그 건의를 맡는 관리자만 열 수 있다 (공유 링크도 같은 규칙). 건의는 등록 뒤 고치거나 지울 수 없다.
 */
@Getter
@Setter
public class SuggestionDetailResponse {
    private Long suggestionId;
    private String audience;
    private String category;
    private String title;
    private String content;     // 마크다운 (게시판 본문과 같은 형식)
    private List<SuggestionAttachmentResponse> attachments;  // 첨부파일 목록 (본문 이미지는 content 안에)
    private String status;
    private String answer;
    private LocalDateTime answeredAt;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;
    private Boolean isMine;     // 작성자 본인인가 — 답변 알림 끄기(종) 버튼은 본인에게만
    private Boolean canManage;  // 이 건의를 맡는 관리자인가 — '관리자 페이지로' 버튼

    public static SuggestionDetailResponse of(SuggestionRow row, List<SuggestionAttachmentResponse> attachments,
                                              boolean mine, boolean manage) {
        SuggestionDetailResponse r = new SuggestionDetailResponse();
        r.setSuggestionId(row.getSuggestionId());
        r.setAudience(row.getAudience());
        r.setCategory(row.getCategory());
        r.setTitle(row.getTitle());
        r.setContent(row.getContent());
        r.setAttachments(attachments);
        r.setStatus(row.getStatus());
        r.setAnswer(row.getAnswer());
        r.setAnsweredAt(row.getAnsweredAt());
        r.setCreatedAt(row.getCreatedAt());
        r.setUpdatedAt(row.getUpdatedAt());
        r.setIsMine(mine);
        r.setCanManage(manage);
        return r;
    }
}
