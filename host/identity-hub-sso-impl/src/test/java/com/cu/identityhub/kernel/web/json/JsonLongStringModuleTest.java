package com.cu.identityhub.kernel.web.json;

import com.cu.identityhub.core.json.JsonLongString;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.json.JsonMapper;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 验证注解字段转为字符串、未注解数字保持数字，并确认协议数字不受影响。
 *
 * @author kewen
 * @since 2026-12-09
 */
class JsonLongStringModuleTest {

    private final JsonMapper mapper = JsonMapper.builder()
            .addModule(new JsonLongStringModule())
            .build();

    @Test
    void serializesOnlyAnnotatedIdsAsStrings() throws Exception {
        String json = mapper.writeValueAsString(new Sample(
                9007199254740993L, 10L, 3600L, List.of(9007199254740993L, 9007199254740994L)));

        assertThat(json).contains("\"id\":\"9007199254740993\"");
        assertThat(json).contains("\"total\":10");
        assertThat(json).contains("\"expiresIn\":3600");
        assertThat(json).contains("\"ids\":[\"9007199254740993\",\"9007199254740994\"]");
    }

    @Test
    void deserializesStringAndNumberIds() throws Exception {
        Sample sample = mapper.readValue(
                "{\"id\":\"9007199254740993\",\"total\":10,\"expiresIn\":3600,"
                        + "\"ids\":[\"9007199254740993\",9007199254740994]}",
                Sample.class);

        assertThat(sample.id()).isEqualTo(9007199254740993L);
        assertThat(sample.ids()).containsExactly(9007199254740993L, 9007199254740994L);
        assertThat(sample.total()).isEqualTo(10L);
        assertThat(sample.expiresIn()).isEqualTo(3600L);
    }

    /**
     * 测试用 DTO：只有 id / ids 标注注解。
     *
     * @param id        雪花 ID
     * @param total     计数，必须保持数字
     * @param expiresIn 协议数字，必须保持数字
     * @param ids       ID 列表
     * @author kewen
     * @since 2026-12-09
     */
    private record Sample(
            @JsonLongString Long id,
            long total,
            long expiresIn,
            @JsonLongString List<Long> ids) {
    }
}
