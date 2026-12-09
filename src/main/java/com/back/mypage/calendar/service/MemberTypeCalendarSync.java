package com.back.mypage.calendar.service;

import com.back.event.dto.EventAudience;
import com.back.mypage.calendar.dto.CalendarLinkScope;
import com.back.mypage.calendar.dto.GoogleCalendarLink;
import com.back.mypage.calendar.dto.KakaoCalendarLink;
import com.back.mypage.calendar.mapper.GoogleCalendarMapper;
import com.back.mypage.calendar.mapper.IcsFeedMapper;
import com.back.mypage.calendar.mapper.KakaoCalendarMapper;
import com.back.mypage.calendar.mapper.NaverCalendarMapper;
import com.back.mypage.notification.dto.NotificationType;
import com.back.mypage.notification.service.NotificationPublisher;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.List;

/**
 * 회원 구분(재학생 ↔ 동문회)이 바뀐 뒤 연동 캘린더를 맞추고 본인에게 알린다 (PM 2026-11-30).
 *
 * 재학생 → 동문회 (졸업): 연동마다 받기 스위치를 '둘 다'로 바꾸고 동문회 일정을 채워 넣는다.
 *   재학생 시절 넣어 둔 일정은 그대로 둔다. 한쪽만 받고 싶으면 마이페이지 설정에서 끄면 된다 (PM: 기본은 둘 다).
 * 동문회 → 재학생 (잘못 바꾼 것을 되돌리는 경우): 재학생 일정만 받게 하고, 이제 볼 수 없는 동문회 전용 일정은 캘린더에서 뺀다.
 * 네이버·카카오를 받기 없이 연동만 해 둔 경우('이 일정만 담기', PM 2026-12-09)는 스위치를 켜지 않는다 — 받겠다고 한 적이 없다.
 *   카카오는 볼 수 없게 된 담아 둔 일정만 뺀다.
 *
 * 서버가 바꿔 줄 수 있는 것: 구글·네이버·카카오 연동, 회원 전용 구독 주소.
 * 서버가 못 바꾸는 것: 예전 공개 구독 주소(calendar.ics)로 아이폰에 구독해 둔 것 — 누가 구독했는지 알 수 없다.
 *   그래서 알림 본문에 넣지 않고, 다음 접속 때 프론트가 아이폰에서만 '다시 구독해 주세요' 를 덧붙인다.
 *
 * 알림(MEMBER_TYPE)은 알림함 + 푸시로 바로 가고, 다음 접속 때 프론트가 안 읽은 이 알림을 창으로 한 번 띄운다.
 * 커밋 뒤에 불러야 한다 — 연동 쪽은 users 의 새 신분을 다시 읽어 판정한다.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class MemberTypeCalendarSync {

    private final GoogleCalendarMapper googleMapper;
    private final NaverCalendarMapper naverMapper;
    private final KakaoCalendarMapper kakaoMapper;
    private final IcsFeedMapper icsMapper;
    private final GoogleCalendarSyncService googleSync;
    private final NaverCalendarService naverService;
    private final KakaoCalendarService kakaoService;
    private final NotificationPublisher publisher;

    public void onMemberTypeChanged(Long userId, String from, String to) {
        if (to == null || to.equals(from)) {
            return;
        }
        boolean toAlumni = EventAudience.ALUMNI.equals(to);
        boolean student = true;
        boolean alumni = toAlumni;
        List<String> switched = new ArrayList<>();

        try {
            GoogleCalendarLink google = googleMapper.findByUserId(userId);
            if (google != null) {
                boolean oldS = google.studentOn(), oldA = google.alumniOn();
                googleMapper.updateScopes(userId, student, alumni);
                if (toAlumni) {
                    googleSync.syncAddedScopes(userId, oldS, oldA);
                } else {
                    googleSync.removeInvisible(googleMapper.findByUserId(userId));
                }
                switched.add("구글 캘린더");
            }
        } catch (Exception e) {
            log.warn("신분 변경 - 구글 캘린더 맞추기 실패 userId={}: {}", userId, e.getMessage());
        }
        try {
            CalendarLinkScope naver = naverMapper.findByUserId(userId);
            if (naver != null && (naver.studentOn() || naver.alumniOn())) {
                boolean oldS = naver.studentOn(), oldA = naver.alumniOn();
                naverMapper.updateScopes(userId, student, alumni);
                if (toAlumni) {
                    naverService.pushAddedScopes(userId, oldS, oldA);
                }
                switched.add("네이버 캘린더");
            }
        } catch (Exception e) {
            log.warn("신분 변경 - 네이버 캘린더 맞추기 실패 userId={}: {}", userId, e.getMessage());
        }
        try {
            KakaoCalendarLink kakao = kakaoMapper.findByUserId(userId);
            if (kakao != null && !kakao.studentOn() && !kakao.alumniOn()) {
                if (!toAlumni) {
                    kakaoService.removeInvisible(kakao); // 받기 없이 연동만 — 스위치는 그대로, 담아 둔 동문회 전용 일정만 뺀다
                }
            } else if (kakao != null) {
                boolean oldS = kakao.studentOn(), oldA = kakao.alumniOn();
                kakaoMapper.updateScopes(userId, student, alumni);
                if (toAlumni) {
                    kakaoService.syncAddedScopes(userId, oldS, oldA);
                } else {
                    kakaoService.removeInvisible(kakaoMapper.findByUserId(userId));
                }
                switched.add("톡캘린더");
            }
        } catch (Exception e) {
            log.warn("신분 변경 - 톡캘린더 맞추기 실패 userId={}: {}", userId, e.getMessage());
        }
        try {
            if (icsMapper.findByUserId(userId) != null) {
                icsMapper.updateScopes(userId, student, alumni);
                switched.add("아이폰 전용 구독");
            }
        } catch (Exception e) {
            log.warn("신분 변경 - 전용 구독 주소 맞추기 실패 userId={}: {}", userId, e.getMessage());
        }

        notifyMember(userId, toAlumni, switched);
        log.info("신분 변경 연동 맞추기 - userId={}, {} → {}, 바꾼 연동={}", userId, from, to, switched);
    }

    private void notifyMember(Long userId, boolean toAlumni, List<String> switched) {
        String title = toAlumni ? "동문회 회원이 되셨어요" : "재학생 회원으로 바뀌었어요";
        StringBuilder message = new StringBuilder(toAlumni
                ? "이제 메인 달력에 동문회 일정이 기본으로 보이고, 공지사항은 동문회 공지로 바뀌어요."
                : "이제 메인 달력에 재학생 일정이 보이고, 공지사항은 재학생 공지로 바뀌어요.");
        if (!switched.isEmpty()) {
            String names = String.join("·", switched);
            message.append(' ').append(toAlumni
                    ? names + "에 이제 동문회 일정도 함께 들어가요. 한쪽만 받고 싶으면 마이페이지 설정에서 끌 수 있어요."
                    : names + "은 재학생 일정만 받도록 바꾸고, 동문회 전용 일정은 뺐어요.");
        }
        try {
            publisher.publish(userId, NotificationType.MEMBER_TYPE, "settings", null, null, title, message.toString());
        } catch (Exception e) {
            log.warn("신분 변경 알림 실패 userId={}: {}", userId, e.getMessage());
        }
    }
}
