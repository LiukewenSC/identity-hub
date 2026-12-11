package com.cu.identityhub.host.permission;

import org.junit.jupiter.api.Test;
import tools.jackson.databind.ObjectMapper;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * 验证操作目录 JSON 的编解码、默认名称和非法操作码拒绝。
 *
 * @author kewen
 * @since 2026-12-10
 */
class OperationCatalogCodecTest {

    private final OperationCatalogCodec codec = new OperationCatalogCodec(new ObjectMapper());

    @Test
    void parsesAndSerializesOperationCatalog() {
        assertThat(codec.parse(null)).isEmpty();
        assertThat(codec.parse(" ")).isEmpty();

        List<FunctionOperation> operations = codec.parse("""
                [{"code":"read","name":"查看","endpoint":"GET /api/users"},
                 {"code":"create"}]
                """);
        assertThat(operations).extracting(FunctionOperation::code).containsExactly("read", "create");
        assertThat(operations.get(0).endpoint()).isEqualTo("GET /api/users");
        assertThat(operations.get(1).name()).isEqualTo("create");

        String json = codec.serialize(operations);
        assertThat(json).contains("\"read\"").contains("\"create\"");
        assertThat(codec.containsOperation(operations, "read")).isTrue();
        assertThat(codec.containsOperation(operations, "delete")).isFalse();
    }

    @Test
    void rejectsDuplicateWildcardAndInvalidCodes() {
        assertThatThrownBy(() -> codec.normalize(List.of(
                new FunctionOperation("read", "查看", null),
                new FunctionOperation("read", "重复", null))))
                .isInstanceOf(PermissionException.class);
        assertThatThrownBy(() -> codec.normalize(List.of(
                new FunctionOperation("*", "全部", null))))
                .isInstanceOf(PermissionException.class);
        assertThatThrownBy(() -> codec.normalize(List.of(
                new FunctionOperation("has:colon", "非法", null))))
                .isInstanceOf(PermissionException.class);
        assertThatThrownBy(() -> codec.parse("{\"code\":\"read\"}"))
                .isInstanceOf(PermissionException.class);
    }
}
