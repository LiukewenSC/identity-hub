package com.cu.identityhub.host.userdirectory.internal.mapper;

/**
 * 用户列表联表查询的原始行：由 Mapper 填充，再由用户管理仓储转换为 UserSummary。
 *
 * @author kewen
 * @since 2026-12-09
 */
public class UserSummaryRow {

    /** 用户数字 ID。 */
    private long id;

    /** 工号。 */
    private String employeeNo;

    /** 用户名。 */
    private String username;

    /** 姓名。 */
    private String name;

    /** 昵称。 */
    private String nickName;

    /** 邮箱。 */
    private String email;

    /** 手机号。 */
    private String phone;

    /** 性别。 */
    private Integer gender;

    /** 是否启用。 */
    private boolean enabled;

    /** 是否锁定。 */
    private boolean locked;

    /** 是否归档。 */
    private boolean archived;

    /** 主部门数字 ID；没有主部门时为空。 */
    private Long primaryDeptId;

    /** 主部门编码。 */
    private String primaryDeptCode;

    /** 主部门名称。 */
    private String primaryDeptName;

    /** 兼职部门数量。 */
    private int partTimeCount;

    /** 头像文件 ID，可为空。 */
    private Long avatarFileId;

    public long getId() {
        return id;
    }

    public void setId(long id) {
        this.id = id;
    }

    public String getEmployeeNo() {
        return employeeNo;
    }

    public void setEmployeeNo(String employeeNo) {
        this.employeeNo = employeeNo;
    }

    public String getUsername() {
        return username;
    }

    public void setUsername(String username) {
        this.username = username;
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public String getNickName() {
        return nickName;
    }

    public void setNickName(String nickName) {
        this.nickName = nickName;
    }

    public String getEmail() {
        return email;
    }

    public void setEmail(String email) {
        this.email = email;
    }

    public String getPhone() {
        return phone;
    }

    public void setPhone(String phone) {
        this.phone = phone;
    }

    public Integer getGender() {
        return gender;
    }

    public void setGender(Integer gender) {
        this.gender = gender;
    }

    public boolean isEnabled() {
        return enabled;
    }

    public void setEnabled(boolean enabled) {
        this.enabled = enabled;
    }

    public boolean isLocked() {
        return locked;
    }

    public void setLocked(boolean locked) {
        this.locked = locked;
    }

    public boolean isArchived() {
        return archived;
    }

    public void setArchived(boolean archived) {
        this.archived = archived;
    }

    public Long getPrimaryDeptId() {
        return primaryDeptId;
    }

    public void setPrimaryDeptId(Long primaryDeptId) {
        this.primaryDeptId = primaryDeptId;
    }

    public String getPrimaryDeptCode() {
        return primaryDeptCode;
    }

    public void setPrimaryDeptCode(String primaryDeptCode) {
        this.primaryDeptCode = primaryDeptCode;
    }

    public String getPrimaryDeptName() {
        return primaryDeptName;
    }

    public void setPrimaryDeptName(String primaryDeptName) {
        this.primaryDeptName = primaryDeptName;
    }

    public Long getAvatarFileId() {
        return avatarFileId;
    }

    public void setAvatarFileId(Long avatarFileId) {
        this.avatarFileId = avatarFileId;
    }

    public int getPartTimeCount() {
        return partTimeCount;
    }

    public void setPartTimeCount(int partTimeCount) {
        this.partTimeCount = partTimeCount;
    }
}
