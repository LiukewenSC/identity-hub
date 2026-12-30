package com.cu.identityhub.admin.user.dto;

import com.cu.identityhub.core.json.JsonLongString;

import java.util.List;
import java.util.Map;

/**
 * 修改用户请求：工号不可修改，部门集合整体替换，USER 类型字典值按需全量替换。
 *
 * @param dicts USER 类型字典编码到字符串值映射，null 或省略时保留原值
 * @author kewen
 * @since 2026-12-08
 */
public record UpdateUserReq(
        String username,
        String name,
        String nickName,
        String email,
        String phone,
        Integer gender,
        @JsonLongString Long primaryDeptId,
        @JsonLongString List<Long> partTimeDeptIds,
        Map<String, String> dicts) {
}
