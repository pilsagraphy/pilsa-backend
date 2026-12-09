package com.back.mypage.calendar.service;

import com.back.global.oauth.GoogleIntegrationException;
import com.back.mypage.calendar.dto.CalendarLinkScope;
import com.back.mypage.calendar.dto.GoogleCalendarLink;
import com.back.mypage.calendar.dto.KakaoCalendarLink;
import com.back.mypage.calendar.mapper.GoogleCalendarMapper;
import com.back.mypage.calendar.mapper.IcsFeedMapper;
import com.back.mypage.calendar.mapper.KakaoCalendarMapper;
import com.back.mypage.calendar.mapper.NaverCalendarMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

/**
 * 연동 캘린더의 받기 스위치(재학생 일정 / 동문회 일정) 켜고 끄기 (PM 2026-11-29).
 *
 * 켠 쪽 일정은 곧바로 채워 넣고(비동기), 끈 쪽 일정은 회원이 원하면(removeEvents) 캘린더에서 지운다.
 * 전체 일정은 다른 쪽 스위치가 켜져 있으면 남는다. 둘 다 끄는 것은 받지 않고 연동 해제(DELETE)로 하게 한다 —
 * 아무것도 안 받는 연동이 토큰만 쥐고 남는 상태를 만들지 않기 위해서다.
 * 예외는 달력의 '이 일정만 담기'로 시작한 연동(둘 다 끔, CalendarScopeChoice) — 그 상태에서 하나를 켜는 것은 된다.
 *
 * 네이버는 넣기만 되는 API 라(수정·삭제 없음) 끈 쪽 일정을 지울 수 없다 — removeEvents 를 무시하고 0건을 돌려준다.
 * 트랜잭션을 걸지 않는다: 스위치 저장이 먼저 커밋돼야 비동기 채우기가 새 스위치를 읽는다.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class CalendarScopeService {

    private final GoogleCalendarMapper googleMapper;
    private final KakaoCalendarMapper kakaoMapper;
    private final NaverCalendarMapper naverMapper;
    private final IcsFeedMapper icsMapper;
    private final GoogleCalendarSyncService googleSync;
    private final KakaoCalendarService kakaoService;
    private final NaverCalendarService naverService;

    public record Result(boolean syncStudent, boolean syncAlumni, int removedEvents) {
    }

    public Result update(String provider, Long userId, boolean student, boolean alumni, boolean removeEvents) {
        return switch (provider) {
            case GoogleCalendarService.PROVIDER -> updateGoogle(userId, student, alumni, removeEvents);
            case KakaoCalendarService.PROVIDER -> updateKakao(userId, student, alumni, removeEvents);
            case NaverCalendarService.PROVIDER -> updateNaver(userId, student, alumni);
            case IcsFeedService.PROVIDER -> updateIcs(userId, student, alumni);
            default -> throw new GoogleIntegrationException("알 수 없는 캘린더입니다. (google · naver · kakao · ics)", HttpStatus.NOT_FOUND);
        };
    }

    private Result updateGoogle(Long userId, boolean student, boolean alumni, boolean removeEvents) {
        GoogleCalendarLink link = googleMapper.findByUserId(userId);
        if (link == null) throw notLinked("구글 캘린더");
        boolean oldStudent = link.studentOn();
        boolean oldAlumni = link.alumniOn();
        validate(link, student, alumni);
        googleMapper.updateScopes(userId, student, alumni);
        link.setSyncStudent(student);
        link.setSyncAlumni(alumni);
        int removed = removeEvents ? googleSync.removeDroppedScopes(link, oldStudent, oldAlumni) : 0;
        googleSync.syncAddedScopes(userId, oldStudent, oldAlumni);
        log.info("구글 캘린더 받기 스위치 - userId={}, 재학생 {}→{}, 동문회 {}→{}, 지운 일정={}",
                userId, oldStudent, student, oldAlumni, alumni, removed);
        return new Result(student, alumni, removed);
    }

    private Result updateKakao(Long userId, boolean student, boolean alumni, boolean removeEvents) {
        KakaoCalendarLink link = kakaoMapper.findByUserId(userId);
        if (link == null) throw notLinked("톡캘린더");
        boolean oldStudent = link.studentOn();
        boolean oldAlumni = link.alumniOn();
        validate(link, student, alumni);
        kakaoMapper.updateScopes(userId, student, alumni);
        link.setSyncStudent(student);
        link.setSyncAlumni(alumni);
        int removed = removeEvents ? kakaoService.removeDroppedScopes(link, oldStudent, oldAlumni) : 0;
        kakaoService.syncAddedScopes(userId, oldStudent, oldAlumni);
        log.info("톡캘린더 받기 스위치 - userId={}, 재학생 {}→{}, 동문회 {}→{}, 지운 일정={}",
                userId, oldStudent, student, oldAlumni, alumni, removed);
        return new Result(student, alumni, removed);
    }

    private Result updateNaver(Long userId, boolean student, boolean alumni) {
        CalendarLinkScope link = naverMapper.findByUserId(userId);
        if (link == null) throw notLinked("네이버 캘린더");
        boolean oldStudent = link.studentOn();
        boolean oldAlumni = link.alumniOn();
        validate(link, student, alumni);
        naverMapper.updateScopes(userId, student, alumni);
        naverService.pushAddedScopes(userId, oldStudent, oldAlumni);
        log.info("네이버 캘린더 받기 스위치 - userId={}, 재학생 {}→{}, 동문회 {}→{}", userId, oldStudent, student, oldAlumni, alumni);
        return new Result(student, alumni, 0);
    }

    /** 전용 구독 주소 — 스위치만 바꾸면 된다. 구독 앱이 다음에 가져갈 때 새 스위치대로 걸러진다(넣고 지우는 일이 없다) */
    private Result updateIcs(Long userId, boolean student, boolean alumni) {
        CalendarLinkScope link = icsMapper.findByUserId(userId);
        if (link == null) throw notLinked("전용 구독 주소");
        validate(link, student, alumni);
        icsMapper.updateScopes(userId, student, alumni);
        return new Result(student, alumni, 0);
    }

    private void validate(CalendarLinkScope link, boolean student, boolean alumni) {
        if (!student && !alumni) {
            throw new GoogleIntegrationException("하나는 켜 두어야 해요. 모두 끄려면 연동을 해제해 주세요.", HttpStatus.BAD_REQUEST);
        }
        if (alumni && !link.canChooseAlumni()) {
            throw new GoogleIntegrationException("동문회 일정은 동문회 회원만 받을 수 있어요.", HttpStatus.FORBIDDEN);
        }
        if (!student && !link.canChooseAlumni()) {
            throw new GoogleIntegrationException("재학생 일정을 끄려면 연동을 해제해 주세요.", HttpStatus.BAD_REQUEST);
        }
    }

    private static GoogleIntegrationException notLinked(String what) {
        return new GoogleIntegrationException("연동된 " + what + "가 없습니다.", HttpStatus.NOT_FOUND);
    }
}
