package com.back.suggestion.dto;

import lombok.Getter;

/**
 * 건의 파일 선업로드 응답 (POST /api/user/suggestions/files) — 게시판 AttachmentUploadResponse 와 같은 모양, 주소만 건의용.
 *  - url      : 본문 마크다운에 심는 값. 인증형 조회 API 주소다
 *  - markdown : 그대로 본문에 붙여 넣으면 되는 마크다운 (이미지면 ![], 그 외는 [])
 */
@Getter
public class SuggestionFileUploadResponse {

    public static final String URL_PREFIX = "/api/user/suggestions/files/";

    private final Long attachmentId;
    private final String url;
    private final String originName;
    private final Long fileSize;
    private final Boolean isImage;
    private final String usageType;
    private final String markdown;

    public SuggestionFileUploadResponse(Long attachmentId, String originName, Long fileSize, boolean isImage, String usageType) {
        this.attachmentId = attachmentId;
        this.url = URL_PREFIX + attachmentId;
        this.originName = originName;
        this.fileSize = fileSize;
        this.isImage = isImage;
        this.usageType = usageType;
        String text = originName == null ? "" : originName.replace("[", "\\[").replace("]", "\\]");
        this.markdown = (isImage ? "!" : "") + "[" + text + "](" + this.url + ")";
    }
}
