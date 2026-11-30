package com.back.mypage.calendar.controller;

import com.back.event.dto.EventAudience;
import com.back.global.security.AuthUtils;
import com.back.mypage.calendar.service.IcsFeedService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.Getter;
import lombok.RequiredArgsConstructor;
import lombok.Setter;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.nio.charset.StandardCharsets;
import java.util.Map;

@RestController
@RequiredArgsConstructor
@Tag(name = "마이페이지-전용 구독 주소")
public class IcsFeedController {

    private final IcsFeedService feedService;

    @Getter
    @Setter
    public static class CreateRequest {
        private Boolean student; // 재학생 일정 받기 (비우면 신분 기본값)
        private Boolean alumni;  // 동문회 일정 받기 (동문회 회원·관리자만)
    }

    @Operation(summary = "전용 구독 주소 - 상태",
            description = """
                    아이폰·맥 캘린더 '구독'용 회원 전용 주소 (PM 2026-11-30). 공개 주소(calendar.ics)와 달리 동문회 전용 일정도
                    받을 수 있고, 신분을 매번 다시 읽어 졸업해도 다시 구독할 필요가 없다.

                    ### 응답 예시
                    ```json
                    { "linked": true, "feedPath": "/api/event/feed/Xk3....ics", "syncStudent": false, "syncAlumni": true,
                      "lastFetchedAt": "2026-11-30 09:12:00" }
                    ```
                    `feedPath` 앞에 `webcal://{서비스 도메인}` 을 붙여 열면 OS 가 구독 창을 띄운다.
                    `lastFetchedAt` 이 비어 있으면 아직 한 번도 구독 앱이 가져가지 않은 것이다.
                    받을 일정은 `PUT /api/user/mypage/calendar/ics/scopes` 로 바꾼다.""")
    @GetMapping("/api/user/mypage/calendar/ics")
    public ResponseEntity<Map<String, Object>> status() {
        return ResponseEntity.ok(feedService.getStatus(AuthUtils.currentUserId()));
    }

    @Operation(summary = "전용 구독 주소 - 만들기 (있으면 그대로)",
            description = """
                    요청: `{ "student": true, "alumni": true }` (둘 다 비우면 신분 기본값 — 재학생=재학생 일정, 동문회=동문회 일정만).
                    이미 있으면 같은 주소를 돌려주고 받을 일정만 맞춘다. 응답은 상태 조회와 같다.""")
    @PostMapping("/api/user/mypage/calendar/ics")
    public ResponseEntity<Map<String, Object>> create(@RequestBody(required = false) CreateRequest request) {
        String memberType = AuthUtils.memberType();
        boolean canChooseAlumni = EventAudience.canSeeAlumni(memberType, AuthUtils.adminLevel());
        Boolean student = request == null ? null : request.getStudent();
        Boolean alumni = request == null ? null : request.getAlumni();
        return ResponseEntity.ok(feedService.create(AuthUtils.currentUserId(), student, alumni, memberType, canChooseAlumni));
    }

    @Operation(summary = "전용 구독 주소 - 해제",
            description = "주소를 없앤다. 옛 주소는 곧바로 404 — 구독 앱에서는 다음 갱신 때 일정이 사라진다. 실패: 404(만든 주소 없음)")
    @DeleteMapping("/api/user/mypage/calendar/ics")
    public ResponseEntity<Map<String, String>> delete() {
        feedService.delete(AuthUtils.currentUserId());
        return ResponseEntity.ok(Map.of("message", "전용 구독 주소를 없앴어요."));
    }

    @Operation(summary = "전용 구독 피드 (ICS, 구독 앱이 호출)",
            description = """
                    아이폰·맥 캘린더가 몇 시간마다 가져가는 주소. **프론트가 직접 부르는 API 가 아니다.**
                    로그인 없이 열리고(/api/event/** 공개), token 이 곧 권한이다. 없는·해제한·탈퇴한 주소면 404.""")
    @GetMapping("/api/event/feed/{token}.ics")
    public ResponseEntity<byte[]> feed(@Parameter(description = "전용 주소 token") @PathVariable("token") String token) {
        String body = feedService.buildFeed(token);
        if (body == null) {
            return ResponseEntity.status(HttpStatus.NOT_FOUND).build();
        }
        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType("text/calendar; charset=UTF-8"))
                .header("Content-Disposition", "inline; filename=\"pilsagraphy.ics\"")
                // 주소가 곧 권한이라 중간 캐시에 남기지 않는다
                .header("Cache-Control", "private, no-store")
                .body(body.getBytes(StandardCharsets.UTF_8));
    }
}
