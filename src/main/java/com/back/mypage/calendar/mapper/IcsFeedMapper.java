package com.back.mypage.calendar.mapper;

import com.back.mypage.calendar.dto.IcsFeedLink;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

/** 회원 전용 구독 주소 (user_calendar_feed) */
@Mapper
public interface IcsFeedMapper {

    IcsFeedLink findByUserId(@Param("userId") Long userId);

    /** 구독 앱이 가져갈 때 — 탈퇴 회원의 주소는 없는 것으로 */
    IcsFeedLink findByToken(@Param("token") String token);

    void insert(@Param("userId") Long userId, @Param("token") String token,
                @Param("student") boolean student, @Param("alumni") boolean alumni);

    void updateScopes(@Param("userId") Long userId, @Param("student") boolean student, @Param("alumni") boolean alumni);

    void touchFetched(@Param("userId") Long userId);

    int deleteByUserId(@Param("userId") Long userId);
}
