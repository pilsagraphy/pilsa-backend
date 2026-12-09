package com.back.suggestion.mapper;

import com.back.suggestion.dto.SuggestionListItem;
import com.back.suggestion.dto.SuggestionRow;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.util.List;

/** 건의사항 회원 화면 (suggestions). 관리 쿼리는 admin.suggestion 의 AdminSuggestionMapper 가 갖는다 */
@Mapper
public interface SuggestionMapper {

    /** 새 건의 — userId · audience · category · title · content 를 채워 넘기면 suggestionId 가 돌아온다 */
    int insertSuggestion(SuggestionRow row);

    /** 한 건 (삭제된 건의 포함 — 판정은 서비스가 state 로) */
    SuggestionRow findById(@Param("suggestionId") Long suggestionId);

    /** 내 건의 (작성자 기준 — 신분이 바뀌어도 전부). category · keyword(이스케이프된 LIKE 값)는 null 이면 조건 없음 */
    List<SuggestionListItem> findMine(@Param("userId") Long userId,
                                      @Param("category") String category,
                                      @Param("keyword") String keyword,
                                      @Param("size") int size,
                                      @Param("offset") int offset);

    int countMine(@Param("userId") Long userId,
                  @Param("category") String category,
                  @Param("keyword") String keyword);

    /** 새 건의 알림 수신자 — 이 쪽(audience) 건의를 맡는 관리자 = 같은 신분의 관리자 (레벨 무관) */
    List<Long> findAdminIdsByAudience(@Param("audience") String audience);
}
