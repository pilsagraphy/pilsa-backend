package com.back.donation.dto;

import lombok.Getter;
import lombok.Setter;
import java.time.LocalDateTime;

@Getter
@Setter
public class DonationResponse {
    private Long donationId;
    private Long amount;
    private String displayName; // 익명일 경우 '익명후원자'로 변환됨
    private String affiliation;
    private String major;
    private String message;
    private LocalDateTime donatedAt;
    private Boolean isAnonymous;

    private String photoUrl;

    // 입학년도(학번 앞 4자리, 예: 2017) — 화면은 "17학번" 으로 쓴다 (PM 2026-12-09).
    // 공개 API 라 학번 전체는 싣지 않는다. 익명·탈퇴·회원 미연결이면 null
    private Integer admissionYear;
}
