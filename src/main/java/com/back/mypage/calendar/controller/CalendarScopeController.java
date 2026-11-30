package com.back.mypage.calendar.controller;

import com.back.global.security.AuthUtils;
import com.back.mypage.calendar.service.CalendarScopeService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.Getter;
import lombok.RequiredArgsConstructor;
import lombok.Setter;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.LinkedHashMap;
import java.util.Map;

@RestController
@RequiredArgsConstructor
@Tag(name = "마이페이지-캘린더 연동 범위")
public class CalendarScopeController {

    private final CalendarScopeService scopeService;

    @Getter
    @Setter
    public static class ScopeRequest {
        private Boolean student;       // 재학생 일정 받기
        private Boolean alumni;        // 동문회 일정 받기
        private Boolean removeEvents;  // 끈 쪽 일정을 캘린더에서 지울지 (기본 false)
    }

    @Operation(summary = "연동 캘린더 - 재학생/동문회 일정 받기 켜고 끄기",
            description = """
                    이미 연동한 캘린더(구글·네이버·카카오)가 어떤 일정을 받을지 바꾼다 (PM 2026-11-29).
                    `provider` 는 `google` · `naver` · `kakao`.

                    - 재학생 일정(STUDENT) 은 `student`, 동문회 전용(ALUMNI) 은 `alumni` 가 켜져 있을 때 들어간다.
                      전체 일정(MEMBER) 은 둘 중 하나만 켜져 있어도 들어간다.
                    - `alumni` 는 동문회 회원·관리자만 켤 수 있다 (재학생 403). 재학생에게는 재학생 스위치 하나뿐이다.
                    - 둘 다 끄면 400 — 모두 끄려면 `DELETE /api/user/mypage/calendar/{provider}` (연동 해제).
                    - 새로 켠 쪽의 일정(최근 30일 안에 끝난 것 + 앞으로)은 곧바로 채워 넣는다(백그라운드).
                    - `removeEvents=true` 면 끈 쪽 일정을 캘린더에서 지운다. **네이버는 지울 수 없다**(넣기만 되는 API) — 항상 0건.
                    - 연동 전이라면 `GET .../{provider}/authorize?student=&alumni=` 로 처음부터 골라서 연동한다.

                    ### 요청 예시
                    ```json
                    { "student": true, "alumni": true, "removeEvents": false }
                    ```
                    ### 응답 예시
                    ```json
                    { "message": "받을 일정을 바꿨어요.", "syncStudent": true, "syncAlumni": true, "removedEvents": 0 }
                    ```
                    실패: 404(연동 안 함·알 수 없는 provider) · 400(둘 다 끔) · 403(재학생이 동문회 켬)""")
    @PutMapping("/api/user/mypage/calendar/{provider}/scopes")
    public ResponseEntity<Map<String, Object>> updateScopes(
            @Parameter(description = "google · naver · kakao", example = "google") @PathVariable("provider") String provider,
            @RequestBody ScopeRequest request) {
        CalendarScopeService.Result result = scopeService.update(provider, AuthUtils.currentUserId(),
                Boolean.TRUE.equals(request.getStudent()), Boolean.TRUE.equals(request.getAlumni()),
                Boolean.TRUE.equals(request.getRemoveEvents()));
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("message", "받을 일정을 바꿨어요.");
        body.put("syncStudent", result.syncStudent());
        body.put("syncAlumni", result.syncAlumni());
        body.put("removedEvents", result.removedEvents());
        return ResponseEntity.ok(body);
    }
}
