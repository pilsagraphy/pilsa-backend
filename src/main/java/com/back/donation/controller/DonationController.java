package com.back.donation.controller;

import com.back.donation.dto.DonationResponse;
import com.back.donation.exception.DonationException; // 새로 만든 예외 import
import com.back.donation.service.DonationService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@Slf4j
@RestController
@RequestMapping("/api/donations")
@RequiredArgsConstructor
@Tag(name = "명예의전당",
        description = "명예의전당(후원자) 페이지. 비로그인도 열람 가능한 공개 API.")
public class DonationController {

    private final DonationService DonationService;

    @Operation(summary = "후원자 전체 목록 (공개)",
            description = """
                    명예의전당 페이지 진입 시 호출한다. 비로그인 열람 가능(SecurityConfig permitAll).
                    익명 후원이면 displayName 이 서버에서 "익명후원자"로 치환되어 내려간다.
                    admissionYear 는 후원 회원의 입학년도(학번 앞 4자리)다 — 화면은 "17학번" 으로 쓴다.
                    학번 전체는 공개하지 않는다. 익명·탈퇴·회원 미연결이면 null (2026-12-09).

                    ### 요청 예시
                    ```
                    GET /api/donations
                    ```
                    쿼리 없음.

                    ### 응답 예시
                    ```json
                    [
                      {
                        "donationId": 1, "amount": 100000,
                        "displayName": "홍길동", "affiliation": "13기",
                        "major": "컴퓨터공학과", "message": "응원합니다",
                        "donatedAt": "2026-02-20T10:00:00",
                        "isAnonymous": false, "photoUrl": "/uploads/honor/uuid.png",
                        "admissionYear": 2017
                      }
                    ]
                    ```

                    실패: 404 {"message":"등록된 후원 내역이 없습니다."} (후원 데이터가 하나도 없을 때)
                    """)
    @GetMapping
    public ResponseEntity<List<DonationResponse>> getAllDonations() {
        log.info("명예의 전당 목록 조회 요청 시작");

        // Service에서 목록을 가져옴
        List<DonationResponse> list = DonationService.getDonationList();

        // 비어 있으면 빈 목록 — 예전엔 404 를 던져 화면이 오류로 보였다 (관리자가 전부 지울 수도 있으니 정상 상태다, 2026-10-11)
        if (list == null) list = java.util.List.of();
        log.info("명예의 전당 조회 성공 - 총 {}명의 데이터 반환", list.size());
        return ResponseEntity.ok(list);
    }
}
