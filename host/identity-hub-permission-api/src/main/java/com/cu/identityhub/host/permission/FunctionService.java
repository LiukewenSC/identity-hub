package com.cu.identityhub.host.permission;

import java.util.List;

/**
 * 功能资源管理能力。
 *
 * @author kewen
 * @since 2026-12-10
 */
public interface FunctionService {

    /** 返回权限系统下的功能资源。 */
    List<FunctionView> list(long systemId, boolean includeDeleted);

    /** 按 ID 查询功能资源。 */
    FunctionView get(long systemId, long functionId);

    /** 创建功能资源。 */
    FunctionView create(long systemId, CreateFunctionCommand command);

    /** 修改功能名称、描述和操作目录；code 不可修改。 */
    FunctionView update(long systemId, long functionId, UpdateFunctionCommand command);

    /** 启用或禁用功能资源。 */
    FunctionView setEnabled(long systemId, long functionId, boolean enabled);

    /** 软删除功能资源。 */
    void delete(long systemId, long functionId);
}
