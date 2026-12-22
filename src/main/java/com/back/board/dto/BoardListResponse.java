package com.back.board.dto;

import lombok.Getter;
import lombok.Setter;

import java.time.LocalDateTime;

/**
 * 전체조회 목록의 게시글 한 건 정보 (공지/자유/정보 통합).
 * 게시판마다 의미 없는 필드는 기본값(0/false/null)으로 내려간다.
 *  - commentCount / categoryName : 공지사항은 미사용
 *  - isPinned                    : 공지사항 전용(그 외는 false)
 */
@Getter
@Setter
public class BoardListResponse {
    private Long postId;
    private String title;
    private String authorName;
    private int likeCount;
    private int viewCount;
    private int commentCount;
    private String categoryName;
    private Boolean isPinned;
    private Boolean isAnonymous;   // 익명글이면 authorName은 SQL에서 이미 '익명'으로 마스킹되어 내려간다
    private boolean hasAttachment;
    private boolean hasImage;      // 본문에 이미지가 있는가 (제목 옆 이미지 아이콘, PM 2026-12-09)
    private String readScope;      // 글 공개 범위 MEMBER(전체) / STUDENT(재학생 전용) / ALUMNI(동문회 전용)
    private LocalDateTime created;
}
