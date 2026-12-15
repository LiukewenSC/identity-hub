package com.cu.identityhub.host.userdirectory;

/**
 * 头像绑定命令：把一个已上传的头像文件绑定为目标用户的头像。
 *
 * <p>归属校验在域服务内完成：非管理员只能绑定自己上传的文件到自己账号；
 * 管理员可为任意用户绑定（其上传的）头像文件。</p>
 *
 * @param userId       目标用户数字 ID
 * @param fileId       头像文件 ID（业务类型须为 user-avatar）
 * @param actorUserId  操作者数字 ID（本人操作时等于目标用户；管理员操作时为管理员账号 ID）
 * @param administrator 是否管理员操作
 * @author kewen
 * @since 2026-12-15
 */
public record BindAvatarCommand(
        long userId,
        long fileId,
        long actorUserId,
        boolean administrator) {
}
