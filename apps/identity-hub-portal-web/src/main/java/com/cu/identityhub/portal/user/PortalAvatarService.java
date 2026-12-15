package com.cu.identityhub.portal.user;

import com.cu.identityhub.core.exception.BusinessException;
import com.cu.identityhub.core.exception.ErrorCategory;
import com.cu.identityhub.host.file.FileErrors;
import com.cu.identityhub.host.file.FileStorageService;
import com.cu.identityhub.host.file.StoreFileCommand;
import com.cu.identityhub.host.file.FileStreamConsumer;
import com.cu.identityhub.host.file.StoredFileView;
import com.cu.identityhub.host.userdirectory.BindAvatarCommand;
import com.cu.identityhub.host.userdirectory.UserAvatarBizType;
import com.cu.identityhub.host.userdirectory.UserDirectory;
import com.cu.identityhub.host.userdirectory.UserDirectoryException;
import com.cu.identityhub.host.userdirectory.UserErrors;
import com.cu.identityhub.host.userdirectory.UserManagement;
import com.cu.identityhub.host.userdirectory.UserView;
import com.cu.identityhub.kernel.internalclient.InternalAppSession;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.io.InputStream;
import java.util.Optional;

/**
 * 门户头像服务：本人上传并绑定头像、按用户取回头像元数据与内容流。
 *
 * <p>文件内容只经文件服务按 ID 在后端流转，本服务不生成任何文件 URL；
 * 取流端点由门户会话过滤器保护，能进入的用户才有资格读头像。</p>
 *
 * @author kewen
 * @since 2026-12-15
 */
@Service
public class PortalAvatarService {

    /** 用户目录只读查询。 */
    private final UserDirectory userDirectory;

    /** 用户管理（头像绑定在域服务内做归属校验）。 */
    private final UserManagement userManagement;

    /** 文件存储服务。 */
    private final FileStorageService fileStorageService;

    /**
     * 构造门户头像服务。
     *
     * @param userDirectory      用户目录只读查询
     * @param userManagement     用户管理
     * @param fileStorageService 文件存储服务
     */
    public PortalAvatarService(UserDirectory userDirectory,
                               UserManagement userManagement,
                               FileStorageService fileStorageService) {
        this.userDirectory = userDirectory;
        this.userManagement = userManagement;
        this.fileStorageService = fileStorageService;
    }

    /**
     * 解析当前登录人的数字用户 ID：会话里有 userId 时优先用它，
     * 缺失时按工号回查目录（会话建立时的解析可能缺失，保持同一口径）。
     *
     * @param session 门户会话
     * @return 数字用户 ID
     */
    public long resolveCurrentUserId(InternalAppSession session) {
        return currentUserView(session)
                .map(view -> view.getId())
                .orElseThrow(() -> new UserDirectoryException(
                        UserErrors.USER_NOT_FOUND, "sub", "current user not found"));
    }

    /**
     * 查询当前登录人的头像文件 ID（无头像或用户不存在时为空），供 /me 响应使用，不因目录异常阻断登录展示。
     *
     * @param session 门户会话
     * @return 头像文件 ID，可为空
     */
    public Long currentAvatarFileId(InternalAppSession session) {
        return currentUserView(session)
                .map(view -> view.getAvatarFileId())
                .orElse(null);
    }

    /** 按会话统一解析当前登录人视图：有数字 ID 用 ID 查，否则按工号查，两条路径共用同一口径。 */
    private Optional<UserView> currentUserView(InternalAppSession session) {
        if (session.getUserId() != null) {
            return userDirectory.findById(session.getUserId());
        }
        return userDirectory.findByEmployeeNo(session.getSub());
    }

    /**
     * 按工号查询头像文件 ID（换码响应等尚无会话对象的场景使用）。
     *
     * @param employeeNo 工号
     * @return 头像文件 ID，可为空
     */
    public Long avatarFileIdByEmployeeNo(String employeeNo) {
        return userDirectory.findByEmployeeNo(employeeNo)
                .map(view -> view.getAvatarFileId())
                .orElse(null);
    }

    /**
     * 本人上传并绑定头像。先经文件服务落盘并拿到文件 ID，再由用户域校验归属后绑定；
     * 域拒绝绑定时刚上传的文件成为无主文件，由后续清扫回收（不回滚文件服务）。
     *
     * @param session 门户会话
     * @param file    上传的图片文件
     * @return 新头像文件视图
     * @throws BusinessException 文件类型/大小不符策略或存储失败时抛出
     * @throws UserDirectoryException 当前用户不存在或绑定校验失败时抛出
     */
    public StoredFileView uploadSelfAvatar(InternalAppSession session, MultipartFile file) {
        long userId = resolveCurrentUserId(session);
        StoredFileView stored;
        try (InputStream content = file.getInputStream()) {
            stored = fileStorageService.store(new StoreFileCommand(
                    content,
                    file.getOriginalFilename(),
                    UserAvatarBizType.USER_AVATAR,
                    userId,
                    file.getSize()));
        } catch (IOException e) {
            throw new BusinessException(FileErrors.STORAGE_FAILURE, ErrorCategory.UNAVAILABLE,
                    "upload stream unreadable");
        }
        userManagement.bindAvatar(new BindAvatarCommand(userId, stored.id(), userId, false));
        return stored;
    }

    /**
     * 查询用户头像元数据（取流前用于响应头与条件请求）。
     *
     * @param userId 目标用户数字 ID
     * @return 头像文件视图
     */
    public StoredFileView avatarMetadata(long userId) {
        Long avatarFileId = avatarFileIdOfUser(userId);
        return fileStorageService.getMetadata(avatarFileId)
                .orElseThrow(() -> new BusinessException(FileErrors.FILE_NOT_FOUND, ErrorCategory.NOT_FOUND,
                        "file: NOT_FOUND"));
    }

    /**
     * 回调式读取用户头像内容：流由文件服务打开并在回调后关闭，调用方不负责关流。
     *
     * @param userId   目标用户数字 ID
     * @param consumer 内容消费者
     * @throws IOException 消费者读写失败时抛出
     */
    public void streamAvatar(long userId, FileStreamConsumer consumer) throws IOException {
        fileStorageService.read(avatarFileIdOfUser(userId), consumer);
    }

    /** 取用户头像文件 ID；用户不存在或未设置头像统一按资源不存在处理。 */
    private long avatarFileIdOfUser(long userId) {
        Long avatarFileId = userDirectory.findById(userId)
                .orElseThrow(() -> new UserDirectoryException(
                        UserErrors.USER_NOT_FOUND, "id", "user not found"))
                .getAvatarFileId();
        if (avatarFileId == null) {
            throw new BusinessException(FileErrors.FILE_NOT_FOUND, ErrorCategory.NOT_FOUND, "file: NOT_FOUND");
        }
        return avatarFileId;
    }
}
