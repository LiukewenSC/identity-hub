package com.cu.identityhub.host.permission;

import java.util.List;

/**
 * 功能授权管理能力。
 *
 * @author kewen
 * @since 2026-12-10
 */
public interface GrantService {

    /** 查询授权；functionId 和 roleId 均可为空。 */
    List<GrantView> list(long systemId, Long functionId, Long roleId);

    /** 新增一条授权。 */
    GrantView add(long systemId, AddGrantCommand command);

    /** 删除一条授权。 */
    void delete(long systemId, long grantId);

    /** 以传入集合替换某角色的全部授权。 */
    List<GrantView> replaceRoleGrants(long systemId, long roleId, List<GrantItem> grants);
}
