package com.cu.identityhub.admin.file;

import com.cu.identityhub.host.file.StoredFileView;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.servlet.mvc.method.annotation.StreamingResponseBody;

import java.util.concurrent.TimeUnit;

/**
 * 管理端图片取流响应辅助：嗅探类型内联、nosniff、sha256 ETag 条件请求。
 *
 * <p>内容流的打开与关闭由文件服务的回调式读取负责，本辅助只组装响应头与写出体，
 * 调用方传入的写出体在内部以回调方式消费文件流，天然没有关流责任外泄的问题。</p>
 *
 * @author kewen
 * @since 2026-12-15
 */
public final class ImageFileResponses {

    private ImageFileResponses() {
    }

    /**
     * 构建图片流响应；请求头 If-None-Match 命中 ETag 时返回 304 且不执行写出体。
     *
     * @param metadata 文件元数据视图
     * @param body     写出体（内部以回调方式读取文件内容并写入响应输出流）
     * @param request  HTTP 请求
     * @return 图片响应或 304
     */
    public static ResponseEntity<StreamingResponseBody> imageResponse(StoredFileView metadata,
                                                                      StreamingResponseBody body,
                                                                      HttpServletRequest request) {
        String etag = "\"" + metadata.sha256() + "\"";
        if (etag.equals(request.getHeader(HttpHeaders.IF_NONE_MATCH))) {
            return ResponseEntity.status(HttpStatus.NOT_MODIFIED).eTag(etag).build();
        }
        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType(metadata.contentType()))
                .header(HttpHeaders.ETAG, etag)
                .header("X-Content-Type-Options", "nosniff")
                .cacheControl(CacheControl.maxAge(1, TimeUnit.HOURS).cachePrivate())
                .body(body);
    }
}
