package com.cu.identityhub.host.userdirectory;

/**
 * 用户管理能力：供管理端创建、修改、查询、启停、归档和重置密码。
 *
 * <p>所有写操作必须在 user-directory 内部完成引用完整性和至少一个主部门校验；
 * 调用方不得直接访问 ud_user、ud_user_credential 或 ud_user_dept。</p>
 *
 * @author kewen
 * @since 2026-12-08
 */
public interface UserManagement {

    /** 分页查询用户。 */
    UserPage listUsers(UserQuery query);

    /** 查询用户详情，包含部门关系和凭据状态。 */
    UserDetail getUser(long id);

    /** 创建用户并写入初始密码、部门关系。 */
    UserDetail createUser(CreateUserCommand command);

    /** 修改用户资料和部门关系；工号不可修改。 */
    UserDetail updateUser(long id, UpdateUserCommand command);

    /**
     * 绑定头像：校验文件存在且就绪、业务类型为头像类、上传者归属匹配后写入引用，
     * 更换成功后删除旧头像文件。
     */
    UserDetail bindAvatar(BindAvatarCommand command);

    /** 切换用户启用状态。 */
    UserDetail setEnabled(long id, boolean enabled);

    /** 切换用户锁定状态。 */
    UserDetail setLocked(long id, boolean locked);

    /** 归档或恢复用户。 */
    UserDetail setArchived(long id, boolean archived);

    /** 重置密码；只保存哈希。 */
    void resetPassword(long id, String newPassword);

    /** 切换密码凭据启用状态。 */
    void setCredentialEnabled(long id, boolean enabled);
}
