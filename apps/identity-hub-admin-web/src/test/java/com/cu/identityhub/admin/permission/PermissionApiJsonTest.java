package com.cu.identityhub.admin.permission;

import com.cu.identityhub.host.permission.FunctionOperation;
import com.cu.identityhub.host.permission.FunctionView;
import com.cu.identityhub.host.permission.GrantView;
import com.cu.identityhub.host.permission.MenuView;
import com.cu.identityhub.host.permission.PermissionPreview;
import com.cu.identityhub.host.permission.PermissionSystemView;
import com.cu.identityhub.host.permission.RoleView;
import com.cu.identityhub.kernel.web.json.JsonLongStringModule;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.json.JsonMapper;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 验证权限管理响应中的雪花 ID 通过 @JsonLongString 序列化为字符串。
 *
 * @author kewen
 * @since 2026-12-10
 */
class PermissionApiJsonTest {

    private final JsonMapper mapper = JsonMapper.builder()
            .addModule(new JsonLongStringModule())
            .build();

    @Test
    void serializesPermissionIdsAsStrings() {
        assertThat(serialize(new PermissionSystemView(9007199254740993L, "hr", "HR", null, false, true, 1, 1)))
                .contains("\"id\":\"9007199254740993\"");
        assertThat(serialize(new RoleView(9007199254740994L, 9007199254740993L, "admin", "Admin",
                null, true, 1, 1)))
                .contains("\"id\":\"9007199254740994\"")
                .contains("\"systemId\":\"9007199254740993\"");
        assertThat(serialize(new FunctionView(9007199254740995L, 9007199254740993L, "user", "User",
                null, List.of(new FunctionOperation("read", "查看", null)), true, false, 1, 1)))
                .contains("\"id\":\"9007199254740995\"");
        assertThat(serialize(new GrantView(9007199254740996L, 9007199254740993L, 9007199254740995L,
                "user", "read", "hr:ROLE:admin", null, 1, 1)))
                .contains("\"functionId\":\"9007199254740995\"");
        assertThat(serialize(new MenuView(9007199254740997L, 9007199254740993L, 0L, "hr.users", "Users",
                "MENU", "/hr/users", null, null, null, 1, false, null, 9007199254740995L, "read",
                null, false, 1, 1)))
                .contains("\"parentId\":\"0\"")
                .contains("\"functionId\":\"9007199254740995\"");
        assertThat(serialize(new PermissionPreview(9007199254740993L, "E0001", List.of(), List.of(), List.of())))
                .contains("\"systemId\":\"9007199254740993\"");
    }

    private String serialize(Object value) {
        return mapper.writeValueAsString(value);
    }
}
