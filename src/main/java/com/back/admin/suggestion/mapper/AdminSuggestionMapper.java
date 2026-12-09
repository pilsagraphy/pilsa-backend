package com.back.admin.suggestion.mapper;

import com.back.admin.suggestion.dto.AdminSuggestionListItem;
import com.back.admin.suggestion.dto.SuggestionFileResponse;
import com.back.admin.suggestion.dto.SuggestionFileRow;
import com.back.admin.suggestion.dto.SuggestionNoteResponse;
import com.back.admin.suggestion.dto.SuggestionNoteRow;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.util.List;
import java.util.Map;

/** 건의사항 관리 (suggestions · suggestion_notes · suggestion_files). 건의 한 건 조회는 회원 쪽 SuggestionMapper.findById 를 같이 쓴다 */
@Mapper
public interface AdminSuggestionMapper {

    /** audiences 는 이 관리자가 맡는 쪽(비어 있으면 호출하지 않는다). status · category · keyword 는 없으면 조건 없음 */
    List<AdminSuggestionListItem> findList(@Param("audiences") List<String> audiences,
                                           @Param("status") String status,
                                           @Param("category") String category,
                                           @Param("keyword") String keyword,
                                           @Param("size") int size,
                                           @Param("offset") int offset);

    int countList(@Param("audiences") List<String> audiences,
                  @Param("status") String status,
                  @Param("category") String category,
                  @Param("keyword") String keyword);

    /** 상태 필터만 뺀 같은 조건의 상태별 건수 — [{status, cnt}] */
    List<Map<String, Object>> countByStatus(@Param("audiences") List<String> audiences,
                                            @Param("category") String category,
                                            @Param("keyword") String keyword);

    int updateStatus(@Param("suggestionId") Long suggestionId, @Param("status") String status);

    int updateAnswer(@Param("suggestionId") Long suggestionId,
                     @Param("answer") String answer,
                     @Param("adminId") Long adminId);

    // ---------------------------------------------------------------- 관리자 의견

    int insertNote(SuggestionNoteRow row);

    List<SuggestionNoteResponse> findNotes(@Param("suggestionId") Long suggestionId);

    /** 이 건의의 살아 있는 의견인가 — 의견 투표하기·마감이 다른 건의의 의견을 건드리지 못하게 */
    int countNoteInSuggestion(@Param("noteId") Long noteId, @Param("suggestionId") Long suggestionId);


    // ---------------------------------------------------------------- 의견 첨부

    int insertFile(SuggestionFileRow row);

    /** 이 건의의 살아 있는 의견에 붙은 파일 (의견별로 나눠 담는 것은 서비스가) */
    List<SuggestionFileResponse> findFilesBySuggestion(@Param("suggestionId") Long suggestionId);

    SuggestionFileRow findFileRow(@Param("fileId") Long fileId);

    /** 건의 삭제 (관리 레벨 3, 소프트 — deleted_by · deleted_at 기록). 이미 지운 건의면 0 */
    int softDeleteSuggestion(@Param("suggestionId") Long suggestionId, @Param("adminId") Long adminId);

    /** 이관 — 재학생 ↔ 동문회. 답변 전 · 지금 쪽이 from 일 때만 바뀐다(동시 이관 방지). 바뀐 행 수 */
    int updateAudience(@Param("suggestionId") Long suggestionId, @Param("from") String from, @Param("to") String to);
}
