package com.back.poll.service;

import com.back.global.exception.BaseException;
import com.back.poll.dto.PollOptionResponse;
import com.back.poll.dto.PollOptionRow;
import com.back.poll.dto.PollRequest;
import com.back.poll.dto.PollResponse;
import com.back.poll.dto.PollRow;
import com.back.poll.dto.PollVoteRow;
import com.back.poll.mapper.PollMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * 투표 (PM 2026-12-09) — 게시글과 의견란이 같이 쓰는 핵심. 누가 이 대상을 볼 수 있는지는 부르는 쪽이 먼저 판정한다.
 *
 *  - 하나만/여러 개 고르기, 익명/공개, 선택지 추가 허용은 만든 사람이 정한다
 *  - 선택지 추가 허용이면 투표하는 사람도 마감 전까지 선택지를 보탤 수 있다(전체 10개까지). 표가 생겨도 막지 않는다 —
 *    보태기는 이미 던진 표를 건드리지 않는다
 *  - 결과(표 수)는 마감 전에도 늘 보인다. 공개 투표면 고른 사람 이름도 보인다
 *  - 마감 전까지는 표를 바꾸거나 거둘 수 있다
 *  - 마감은 만든 사람만 (게시글 = 글쓴이). 되돌리기 없음
 *  - 게시판마다 켜고 끄는 설정은 없다 — 늘 쓸 수 있다
 *  - 표가 하나라도 생기면 투표 내용(제목·선택지·방식)은 고칠 수 없다 (글 수정에서 바꾸기·빼기 409)
 */
@Slf4j
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class PollService {

    public static final String TARGET_POST = "post";
    public static final String TARGET_SUGGESTION_NOTE = "suggestion_note";

    static final int QUESTION_MAX = 100;
    static final int OPTION_LABEL_MAX = 100;
    static final int OPTIONS_MIN = 2;
    static final int OPTIONS_MAX = 10;

    private final PollMapper pollMapper;

    /**
     * 받은 투표를 다듬고 검사한다 — 앞뒤 공백을 걷고 빈 선택지는 뺀다. 저장 전에 불러 400 을 먼저 낸다
     * (글을 만들고 파일을 저장한 뒤에 실패하면 롤백 보상에 기대게 되므로).
     */
    public PollRequest normalize(PollRequest request) {
        if (request == null) return null;
        String question = request.getQuestion() == null ? "" : request.getQuestion().trim();
        if (question.isEmpty()) {
            throw new BaseException("투표 제목을 입력해 주세요.", HttpStatus.BAD_REQUEST);
        }
        if (question.length() > QUESTION_MAX) {
            throw new BaseException("투표 제목은 " + QUESTION_MAX + "자까지 쓸 수 있어요.", HttpStatus.BAD_REQUEST);
        }
        List<String> options = new ArrayList<>();
        Set<String> seen = new HashSet<>();
        for (String raw : request.getOptions() == null ? List.<String>of() : request.getOptions()) {
            String label = raw == null ? "" : raw.trim();
            if (label.isEmpty()) continue;
            if (label.length() > OPTION_LABEL_MAX) {
                throw new BaseException("선택지는 " + OPTION_LABEL_MAX + "자까지 쓸 수 있어요.", HttpStatus.BAD_REQUEST);
            }
            if (!seen.add(label.toLowerCase(Locale.ROOT))) {
                throw new BaseException("같은 선택지가 두 번 있어요. (" + label + ")", HttpStatus.BAD_REQUEST);
            }
            options.add(label);
        }
        if (options.size() < OPTIONS_MIN) {
            throw new BaseException("선택지를 " + OPTIONS_MIN + "개 이상 넣어 주세요.", HttpStatus.BAD_REQUEST);
        }
        if (options.size() > OPTIONS_MAX) {
            throw new BaseException("선택지는 " + OPTIONS_MAX + "개까지 넣을 수 있어요.", HttpStatus.BAD_REQUEST);
        }
        PollRequest normalized = new PollRequest();
        normalized.setQuestion(question);
        normalized.setOptions(options);
        normalized.setAllowMultiple(Boolean.TRUE.equals(request.getAllowMultiple()));
        normalized.setIsAnonymous(Boolean.TRUE.equals(request.getIsAnonymous()));
        normalized.setAllowAddOption(Boolean.TRUE.equals(request.getAllowAddOption()));
        return normalized;
    }

    /** 새 투표 — normalize 를 거친 값만 받는다 */
    @Transactional
    public Long create(String targetType, Long targetId, Long ownerId, PollRequest normalized) {
        PollRow row = new PollRow();
        row.setTargetType(targetType);
        row.setTargetId(targetId);
        row.setUserId(ownerId);
        row.setQuestion(normalized.getQuestion());
        row.setAllowMultiple(normalized.getAllowMultiple());
        row.setIsAnonymous(normalized.getIsAnonymous());
        row.setAllowAddOption(Boolean.TRUE.equals(normalized.getAllowAddOption()));
        pollMapper.insertPoll(row);
        List<String> options = normalized.getOptions();
        for (int i = 0; i < options.size(); i++) {
            pollMapper.insertOption(row.getPollId(), options.get(i), i + 1, null);
        }
        log.info("투표 생성 - {}:{} pollId: {}, options: {}", targetType, targetId, row.getPollId(), options.size());
        return row.getPollId();
    }

    /** 글 수정에서 투표를 바꾼다 — 표가 있으면 409, 없으면 옛 투표를 지우고 새로 만든다 */
    @Transactional
    public void replace(String targetType, Long targetId, Long ownerId, PollRequest normalized) {
        PollRow current = pollMapper.findActiveByTarget(targetType, targetId);
        if (current != null) {
            requireNoVotes(current);
            pollMapper.softDeletePoll(current.getPollId());
        }
        create(targetType, targetId, ownerId, normalized);
    }

    /** 글 수정에서 투표를 뺀다 — 표가 있으면 409 */
    @Transactional
    public void remove(String targetType, Long targetId) {
        PollRow current = pollMapper.findActiveByTarget(targetType, targetId);
        if (current == null) return;
        requireNoVotes(current);
        pollMapper.softDeletePoll(current.getPollId());
    }

    /** 대상의 투표 (없으면 null) */
    public PollResponse find(String targetType, Long targetId, Long viewerId) {
        PollRow row = pollMapper.findActiveByTarget(targetType, targetId);
        return row == null ? null : build(List.of(row), viewerId).get(row.getPollId());
    }

    /** 여러 대상의 투표를 한 번에 — targetId → 투표 (의견란 목록용) */
    public Map<Long, PollResponse> findAll(String targetType, List<Long> targetIds, Long viewerId) {
        if (targetIds == null || targetIds.isEmpty()) return Collections.emptyMap();
        List<PollRow> rows = pollMapper.findActiveByTargets(targetType, targetIds);
        if (rows.isEmpty()) return Collections.emptyMap();
        Map<Long, PollResponse> byPollId = build(rows, viewerId);
        Map<Long, PollResponse> byTarget = new HashMap<>();
        for (PollRow row : rows) {
            byTarget.put(row.getTargetId(), byPollId.get(row.getPollId()));
        }
        return byTarget;
    }

    /**
     * 투표하기 · 바꾸기 · 거두기(빈 목록). 마감 전까지만.
     * 볼 수 있는지는 부르는 쪽이 판정했다고 보고, 여기서는 투표 자체의 규칙만 본다.
     */
    @Transactional
    public PollResponse vote(String targetType, Long targetId, Long voterId, List<Long> optionIds) {
        PollRow poll = requireLocked(targetType, targetId);
        if (poll.getClosedAt() != null) {
            throw new BaseException("마감된 투표예요.", HttpStatus.CONFLICT);
        }
        Set<Long> picked = new LinkedHashSet<>(optionIds == null ? List.of() : optionIds);
        picked.remove(null);
        if (!Boolean.TRUE.equals(poll.getAllowMultiple()) && picked.size() > 1) {
            throw new BaseException("하나만 고를 수 있는 투표예요.", HttpStatus.BAD_REQUEST);
        }
        Set<Long> valid = new HashSet<>();
        for (PollOptionRow option : pollMapper.findOptions(List.of(poll.getPollId()))) {
            valid.add(option.getOptionId());
        }
        if (!valid.containsAll(picked)) {
            throw new BaseException("이 투표에 없는 선택지예요.", HttpStatus.BAD_REQUEST);
        }
        pollMapper.deleteMyVotes(poll.getPollId(), voterId);
        for (Long optionId : picked) {
            pollMapper.insertVote(poll.getPollId(), optionId, voterId);
        }
        return build(List.of(poll), voterId).get(poll.getPollId());
    }

    /** 선택지 보태기 — 만든 사람이 '선택지 추가 허용'을 켠 투표만, 마감 전, 전체 10개까지 */
    @Transactional
    public PollResponse addOption(String targetType, Long targetId, Long userId, String rawLabel) {
        PollRow poll = requireLocked(targetType, targetId);
        if (!Boolean.TRUE.equals(poll.getAllowAddOption())) {
            throw new BaseException("선택지를 보탤 수 없는 투표예요.", HttpStatus.FORBIDDEN);
        }
        if (poll.getClosedAt() != null) {
            throw new BaseException("마감된 투표예요.", HttpStatus.CONFLICT);
        }
        String label = rawLabel == null ? "" : rawLabel.trim();
        if (label.isEmpty()) {
            throw new BaseException("선택지를 입력해 주세요.", HttpStatus.BAD_REQUEST);
        }
        if (label.length() > OPTION_LABEL_MAX) {
            throw new BaseException("선택지는 " + OPTION_LABEL_MAX + "자까지 쓸 수 있어요.", HttpStatus.BAD_REQUEST);
        }
        List<PollOptionRow> options = pollMapper.findOptions(List.of(poll.getPollId()));
        if (options.size() >= OPTIONS_MAX) {
            throw new BaseException("선택지는 " + OPTIONS_MAX + "개까지예요.", HttpStatus.CONFLICT);
        }
        String key = label.toLowerCase(Locale.ROOT);
        if (options.stream().anyMatch(o -> o.getLabel().toLowerCase(Locale.ROOT).equals(key))) {
            throw new BaseException("이미 있는 선택지예요.", HttpStatus.CONFLICT);
        }
        pollMapper.insertOption(poll.getPollId(), label, options.size() + 1, userId);
        log.info("투표 선택지 추가 - {}:{} pollId: {}, userId: {}", targetType, targetId, poll.getPollId(), userId);
        return build(List.of(poll), userId).get(poll.getPollId());
    }

    /** 마감 — 만든 사람만. 되돌리기 없음 */
    @Transactional
    public PollResponse close(String targetType, Long targetId, Long userId) {
        PollRow poll = requireLocked(targetType, targetId);
        if (!userId.equals(poll.getUserId())) {
            throw new BaseException("투표를 만든 사람만 마감할 수 있어요.", HttpStatus.FORBIDDEN);
        }
        if (poll.getClosedAt() != null) {
            throw new BaseException("이미 마감된 투표예요.", HttpStatus.CONFLICT);
        }
        pollMapper.closePoll(poll.getPollId());
        log.info("투표 마감 - {}:{} pollId: {}, userId: {}", targetType, targetId, poll.getPollId(), userId);
        return find(targetType, targetId, userId);
    }

    /** 표가 하나라도 있는가 — 글 수정 화면이 투표를 잠글지 정할 때 */
    public boolean hasVotes(String targetType, Long targetId) {
        PollRow row = pollMapper.findActiveByTarget(targetType, targetId);
        return row != null && pollMapper.countVotes(row.getPollId()) > 0;
    }

    // ---------------------------------------------------------------- 내부

    private PollRow requireLocked(String targetType, Long targetId) {
        PollRow current = pollMapper.findActiveByTarget(targetType, targetId);
        PollRow locked = current == null ? null : pollMapper.lockPoll(current.getPollId());
        if (locked == null || !"normal".equals(locked.getState())) {
            throw new BaseException("투표를 찾을 수 없어요.", HttpStatus.NOT_FOUND);
        }
        return locked;
    }

    private void requireNoVotes(PollRow poll) {
        if (pollMapper.countVotes(poll.getPollId()) > 0) {
            throw new BaseException("투표가 시작돼서 투표 내용은 고치거나 뺄 수 없어요.", HttpStatus.CONFLICT);
        }
    }

    /** pollId → 응답. 표는 한 번에 읽어 여기서 센다 */
    private Map<Long, PollResponse> build(List<PollRow> rows, Long viewerId) {
        List<Long> pollIds = rows.stream().map(PollRow::getPollId).toList();
        Map<Long, PollResponse> result = new HashMap<>();
        Map<Long, PollOptionResponse> optionById = new HashMap<>();

        for (PollRow row : rows) {
            PollResponse r = new PollResponse();
            r.setPollId(row.getPollId());
            r.setQuestion(row.getQuestion());
            r.setAllowMultiple(Boolean.TRUE.equals(row.getAllowMultiple()));
            r.setIsAnonymous(Boolean.TRUE.equals(row.getIsAnonymous()));
            r.setClosed(row.getClosedAt() != null);
            r.setClosedAt(row.getClosedAt());
            r.setCanClose(row.getClosedAt() == null && viewerId != null && viewerId.equals(row.getUserId()));
            r.setAllowAddOption(Boolean.TRUE.equals(row.getAllowAddOption()));
            result.put(row.getPollId(), r);
        }
        for (PollOptionRow option : pollMapper.findOptions(pollIds)) {
            PollResponse r = result.get(option.getPollId());
            if (r == null) continue;
            PollOptionResponse o = new PollOptionResponse();
            o.setOptionId(option.getOptionId());
            o.setLabel(option.getLabel());
            o.setVoteCount(0);
            o.setVoters(Boolean.TRUE.equals(r.getIsAnonymous()) ? null : new ArrayList<>());
            r.getOptions().add(o);
            optionById.put(option.getOptionId(), o);
        }

        Map<Long, Set<Long>> votersByPoll = new HashMap<>();
        for (PollVoteRow vote : pollMapper.findVotes(pollIds)) {
            PollOptionResponse o = optionById.get(vote.getOptionId());
            PollResponse r = result.get(vote.getPollId());
            if (o == null || r == null) continue;
            o.setVoteCount(o.getVoteCount() + 1);
            if (o.getVoters() != null) o.getVoters().add(vote.getName());
            votersByPoll.computeIfAbsent(vote.getPollId(), k -> new HashSet<>()).add(vote.getUserId());
            if (viewerId != null && viewerId.equals(vote.getUserId())) {
                r.getMyOptionIds().add(vote.getOptionId());
            }
        }
        result.forEach((pollId, r) -> {
            r.setVoterCount(votersByPoll.getOrDefault(pollId, Set.of()).size());
            r.setCanAddOption(Boolean.TRUE.equals(r.getAllowAddOption()) && !Boolean.TRUE.equals(r.getClosed())
                    && r.getOptions().size() < OPTIONS_MAX);
        });
        return result;
    }
}
