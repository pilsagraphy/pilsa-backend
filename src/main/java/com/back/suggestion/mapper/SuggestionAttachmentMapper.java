package com.back.suggestion.mapper;

import com.back.suggestion.dto.SuggestionAttachmentResponse;
import com.back.suggestion.dto.SuggestionAttachmentRow;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.util.List;

/** 건의 본문 이미지·첨부 (suggestion_attachments) — 게시판 AttachmentMapper 와 같은 선업로드 → 연결 → 정리 흐름 */
@Mapper
public interface SuggestionAttachmentMapper {

    int insertPending(SuggestionAttachmentRow row);

    /** 한 건 + 연결된 건의의 작성자 · 대상 · 상태 (내려받기 권한 판정용) */
    SuggestionAttachmentRow findRow(@Param("attachmentId") Long attachmentId);

    /** 내가 올린 미연결 파일만 이 건의에 붙인다 (남의 id · 이미 붙은 id 는 조용히 건너뛴다) */
    int linkToSuggestion(@Param("suggestionId") Long suggestionId,
                         @Param("ids") List<Long> ids,
                         @Param("uploaderId") Long uploaderId);

    /** 상세의 첨부파일 목록 (usage=attachment) */
    List<SuggestionAttachmentResponse> findAttachments(@Param("suggestionId") Long suggestionId);

    List<SuggestionAttachmentRow> findExpiredPending(@Param("hours") int hours);

    /** 아직도 미연결인 행만 지운다 (그 사이 연결된 행은 건너뛴다) */
    int deletePendingByIds(@Param("ids") List<Long> ids);

    List<Long> findExistingIds(@Param("ids") List<Long> ids);

    String findPolicySetting(@Param("code") String code);
}
