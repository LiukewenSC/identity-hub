package com.cu.identityhub.portal.user;

import com.cu.identityhub.core.web.ApiResult;
import com.cu.identityhub.host.file.StoredFileView;
import com.cu.identityhub.kernel.internalclient.InternalAppSession;
import com.cu.identityhub.portal.file.ImageFileResponses;
import com.cu.identityhub.portal.security.PortalSessionFilter;
import com.cu.identityhub.portal.security.dto.PortalMeResp;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.servlet.mvc.method.annotation.StreamingResponseBody;

/**
 * 门户头像端点：本人头像上传与业务取流展示，全部由门户会话过滤器保护。
 *
 * <p>头像不经文件直达 URL：展示请求先由本端点完成会话校验并解析到头像文件 ID，
 * 再向文件服务取流写回；响应头以嗅探类型内联返回并带 nosniff 与内容 ETag。</p>
 *
 * @author kewen
 * @since 2026-12-15
 */
@RestController
@RequestMapping("/api/portal/v1")
public class PortalAvatarController {

    /** 门户头像服务。 */
    private final PortalAvatarService avatarService;

    /**
     * 构造门户头像控制器。
     *
     * @param avatarService 门户头像服务
     */
    public PortalAvatarController(PortalAvatarService avatarService) {
        this.avatarService = avatarService;
    }

    /**
     * 本人上传并更换头像。
     *
     * @param request HTTP 请求（会话属性含当前登录人）
     * @param file    上传的图片文件（表单字段 {@code file}）
     * @return 更新后的当前登录人（含新头像引用）
     */
    @PostMapping(value = "/users/me/avatar", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ApiResult<PortalMeResp> uploadAvatar(HttpServletRequest request,
                                                @RequestParam("file") MultipartFile file) {
        InternalAppSession session = currentSession(request);
        StoredFileView stored = avatarService.uploadSelfAvatar(session, file);
        return ApiResult.ok(new PortalMeResp(session.getSub(), session.getName(), stored.id()));
    }

    /**
     * 取回当前登录人自己的头像图片（位图内联，支持 ETag 条件请求）。
     *
     * @param request HTTP 请求（会话属性含当前登录人）
     * @return 头像图片流或 304
     */
    @GetMapping("/users/me/avatar")
    public ResponseEntity<StreamingResponseBody> myAvatar(HttpServletRequest request) {
        long userId = avatarService.resolveCurrentUserId(currentSession(request));
        return avatar(request, userId);
    }

    /**
     * 取回指定用户的头像图片（位图内联，支持 ETag 条件请求）。
     *
     * @param request HTTP 请求
     * @param userId  目标用户数字 ID（雪花字符串形式亦可，Spring 自动转 long）
     * @return 头像图片流或 304
     */
    @GetMapping("/users/{userId}/avatar")
    public ResponseEntity<StreamingResponseBody> avatar(HttpServletRequest request,
                                                        @PathVariable long userId) {
        StoredFileView metadata = avatarService.avatarMetadata(userId);
        return ImageFileResponses.imageResponse(metadata, outputStream -> {
            // 文件流由文件服务回调式读取：打开与关闭都在服务内，写出体只负责把字节拷到响应。
            avatarService.streamAvatar(userId, (file, input) -> input.transferTo(outputStream));
            outputStream.flush();
        }, request);
    }

    /** 从请求属性取门户会话（过滤器已保证存在）。 */
    private InternalAppSession currentSession(HttpServletRequest request) {
        return (InternalAppSession) request.getAttribute(PortalSessionFilter.SESSION_ATTRIBUTE);
    }
}
