package com.back.poll.mapper;

import com.back.poll.dto.PollOptionRow;
import com.back.poll.dto.PollRow;
import com.back.poll.dto.PollVoteRow;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.util.List;

/** 투표 (polls · poll_options · poll_votes). 대상은 target_type + target_id 로 가리킨다 — post / suggestion_note */
@Mapper
public interface PollMapper {

    /** targetType · targetId · userId · question · allowMultiple · isAnonymous · allowAddOption 을 채워 넘기면 pollId 가 돌아온다 */
    int insertPoll(PollRow row);

    /** userId: 투표하는 사람이 보탠 선택지면 그 사람, 만든 사람이 처음 넣은 선택지면 null */
    int insertOption(@Param("pollId") Long pollId, @Param("label") String label, @Param("sortOrder") int sortOrder,
                     @Param("userId") Long userId);

    /** 대상의 살아 있는 투표 (대상 하나에 하나) */
    PollRow findActiveByTarget(@Param("targetType") String targetType, @Param("targetId") Long targetId);

    List<PollRow> findActiveByTargets(@Param("targetType") String targetType, @Param("targetIds") List<Long> targetIds);

    /** 투표하기 · 마감이 겹치지 않게 행을 잠근다 (마감 직후에 들어온 표가 끼어들지 않게) */
    PollRow lockPoll(@Param("pollId") Long pollId);

    List<PollOptionRow> findOptions(@Param("pollIds") List<Long> pollIds);

    /** 모든 표 + 고른 사람 이름 (고른 순서). 동아리 규모라 한 번에 읽어 서비스가 센다 */
    List<PollVoteRow> findVotes(@Param("pollIds") List<Long> pollIds);

    int countVotes(@Param("pollId") Long pollId);

    /** 표 바꾸기 = 내 표를 지우고 다시 넣는다 (post_likes 처럼 행 삭제가 본질인 예외) */
    int deleteMyVotes(@Param("pollId") Long pollId, @Param("userId") Long userId);

    int insertVote(@Param("pollId") Long pollId, @Param("optionId") Long optionId, @Param("userId") Long userId);

    int closePoll(@Param("pollId") Long pollId);

    /** 글 수정에서 투표를 빼거나 바꿀 때 (표가 하나도 없을 때만 — 서비스가 판정) */
    int softDeletePoll(@Param("pollId") Long pollId);
}
