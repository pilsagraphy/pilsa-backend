package com.back.suggestion.service;

import com.back.suggestion.mapper.SuggestionAttachmentMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.multipart.MultipartFile;

import java.util.Arrays;
import java.util.LinkedHashSet;
import java.util.Locale;
import java.util.Set;

/**
 * 건의사항 파일 공용 규칙 — 회원 본문 이미지·첨부(suggestion_attachments)와 관리자 의견 첨부(suggestion_files)가 같이 쓴다.
 * 확장자는 게시판 첨부와 같은 정책값(policy_settings.upload_image_extensions · upload_file_extensions), 행이 없으면 게시판과 같은 기본값.
 */
@Component
@RequiredArgsConstructor
public class SuggestionFiles {

    static final String DEFAULT_IMAGE_EXTENSIONS = "jpg,jpeg,png,gif,webp,bmp";
    static final String DEFAULT_FILE_EXTENSIONS = "pdf,doc,docx,xls,xlsx,ppt,pptx,txt,csv,md,zip,hwp,hwpx";
    public static final String FALLBACK_CONTENT_TYPE = "application/octet-stream";

    private final SuggestionAttachmentMapper attachmentMapper;

    public Set<String> imageExtensions() {
        return extensions("upload_image_extensions", DEFAULT_IMAGE_EXTENSIONS);
    }

    public Set<String> fileExtensions() {
        return extensions("upload_file_extensions", DEFAULT_FILE_EXTENSIONS);
    }

    private Set<String> extensions(String code, String fallback) {
        String value = attachmentMapper.findPolicySetting(code);
        if (value == null || value.isBlank()) {
            value = fallback;
        }
        Set<String> result = new LinkedHashSet<>();
        Arrays.stream(value.split(","))
                .map(token -> token.trim().toLowerCase(Locale.ROOT))
                .filter(token -> !token.isEmpty())
                .forEach(result::add);
        return result;
    }

    /** 원본 파일명 — 브라우저에 따라 전체 경로가 오면 마지막 조각만, 250자까지 (file_name varchar(250)) */
    public static String originName(MultipartFile file) {
        String name = file.getOriginalFilename();
        if (name == null || name.isBlank()) {
            return "file";
        }
        name = name.substring(Math.max(name.lastIndexOf('/'), name.lastIndexOf('\\')) + 1);
        return name.length() > 250 ? name.substring(0, 250) : name;
    }

    public static String extensionOf(String name) {
        int dot = name.lastIndexOf('.');
        return dot < 0 || dot == name.length() - 1 ? "" : name.substring(dot + 1).toLowerCase(Locale.ROOT);
    }

    /** 게시판 첨부와 같은 규칙 — 이미지는 확장자로 보정, 형식이 깨진 MIME 은 저장하지 않는다 */
    public static String contentType(MultipartFile file, boolean image, String extension) {
        String given = file.getContentType();
        if (image && (given == null || !given.startsWith("image/"))) {
            return "image/" + ("jpg".equals(extension) ? "jpeg" : extension);
        }
        if (given == null || given.isBlank()) {
            return FALLBACK_CONTENT_TYPE;
        }
        try {
            MediaType.parseMediaType(given);
            return given;
        } catch (RuntimeException e) {
            return FALLBACK_CONTENT_TYPE;
        }
    }

    /** 내려줄 MIME — 저장값이 없으면 octet-stream */
    public static String servedContentType(String stored) {
        return stored == null || stored.isBlank() ? FALLBACK_CONTENT_TYPE : stored;
    }

    /** 이미지만 inline (svg 제외 — API 오리진에서 스크립트가 돌 수 있다), 나머지는 내려받기 */
    public static boolean inline(String contentType) {
        return contentType.startsWith("image/") && !contentType.contains("svg");
    }
}
