package com.cu.identityhub.host.dictionary.internal.repository;

import com.baomidou.mybatisplus.core.incrementer.IdentifierGenerator;
import com.cu.identityhub.core.id.SnowflakeIdGenerator;
import com.cu.identityhub.host.dictionary.DictionaryDefinitionView;
import com.cu.identityhub.host.dictionary.DictionaryMaskConfig;
import com.cu.identityhub.host.dictionary.DictionaryOption;
import com.cu.identityhub.host.dictionary.internal.DictionaryMaskConfigCodec;
import com.cu.identityhub.host.dictionary.internal.DictionaryOptionCodec;
import com.cu.identityhub.host.dictionary.internal.mapper.DictDefineMapper;
import com.cu.identityhub.host.dictionary.internal.mapper.DictValueMapper;
import com.cu.identityhub.test.support.MybatisTestSupport;
import org.junit.jupiter.api.Test;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.core.io.ClassPathResource;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.datasource.init.ResourceDatabasePopulator;
import tools.jackson.databind.ObjectMapper;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 数据字典持久化契约测试：验证中央 DDL、原子 upsert、按目标清理与数据字典种子幂等。
 *
 * @author kewen
 * @since 2026-12-30
 */
class DictionaryRepositoryContractTest {

    @Test
    void persistsDefinitionsAndValuesWithUpsertAndCleanup() {
        MybatisTestSupport.Context context = MybatisTestSupport.mysql(
                DictDefineMapper.class, DictValueMapper.class);
        JdbcClient jdbc = context.jdbcClient();
        SnowflakeIdGenerator snowflake = new SnowflakeIdGenerator(1, 2);
        IdentifierGenerator ids = entity -> snowflake.nextId();
        ObjectMapper objectMapper = new ObjectMapper();
        DictionaryRepository repository = new MybatisDictionaryRepository(
                context.mapper(DictDefineMapper.class), context.mapper(DictValueMapper.class),
                new DictionaryOptionCodec(objectMapper), new DictionaryMaskConfigCodec(objectMapper), ids);

        DictionaryDefinitionView user = repository.insertDefinition(new DictionaryDefinitionCreate(
                "USER", "employee_no", "工号", "TEXT", 8, null, List.of(),
                false, true, new DictionaryMaskConfig("PHONE", null, null), null, "备注"), 100L);
        DictionaryDefinitionView level = repository.insertDefinition(new DictionaryDefinitionCreate(
                "USER", "level", "职级", "LIST", null, null,
                List.of(new DictionaryOption("HIGH", "高级"), new DictionaryOption("LOW", "低级")),
                true, false, null, "enc:text", null), 101L);
        DictionaryDefinitionView dept = repository.insertDefinition(new DictionaryDefinitionCreate(
                "DEPT", "category", "分类", "TEXT", 8, null, List.of(),
                false, false, null, null, null), 102L);

        assertThat(user.id()).isPositive();
        assertThat(repository.listDefinitions("USER")).extracting(DictionaryDefinitionView::code)
                .containsExactly("employee_no", "level");
        assertThat(repository.listDefinitions(null)).hasSize(3);
        assertThat(repository.countDefinitions("USER")).isEqualTo(2);
        assertThat(repository.countDefinitions("DEPT")).isEqualTo(1);
        assertThat(repository.pageDefinitions("USER", 1, 1)).extracting(DictionaryDefinitionView::code)
                .containsExactly("level");
        assertThat(repository.findDefinition(user.id()).orElseThrow().remark()).isEqualTo("备注");
        assertThat(repository.findDefinition(user.id()).orElseThrow().options()).isNull();
        assertThat(repository.findDefinition(user.id()).orElseThrow().storageEncrypted()).isFalse();
        assertThat(repository.findDefinition(user.id()).orElseThrow().displayEncrypted()).isTrue();
        assertThat(repository.findDefinition(user.id()).orElseThrow().maskConfig())
                .isEqualTo(new DictionaryMaskConfig("PHONE", null, null));
        assertThat(repository.findDefinition(level.id()).orElseThrow().options())
                .containsExactly(new DictionaryOption("HIGH", "高级"), new DictionaryOption("LOW", "低级"));
        assertThat(repository.existsDefinitionCode("USER", "employee_no", null)).isTrue();
        assertThat(repository.existsDefinitionCode("USER", "employee_no", user.id())).isFalse();
        assertThat(repository.existsDefinitionCode("DEPT", "employee_no", null)).isFalse();

        repository.updateDefinition(user.id(), new DictionaryDefinitionUpdate(
                "新工号", "新备注", 12, null, List.of(), true,
                new DictionaryMaskConfig("CUSTOM", 1, 2), "new-default"), 200L);
        DictionaryDefinitionView updated = repository.findDefinition(user.id()).orElseThrow();
        assertThat(updated.name()).isEqualTo("新工号");
        assertThat(updated.remark()).isEqualTo("新备注");
        assertThat(updated.maxLength()).isEqualTo(12);
        assertThat(updated.defaultValue()).isEqualTo("new-default");
        assertThat(updated.storageEncrypted()).isFalse();
        assertThat(updated.displayEncrypted()).isTrue();
        assertThat(updated.maskConfig()).isEqualTo(new DictionaryMaskConfig("CUSTOM", 1, 2));
        assertThat(updated.updatedAt()).isEqualTo(200L);
        assertThat(updated.createdAt()).isEqualTo(100L);
        assertThat(jdbc.sql("SELECT d.mask_config FROM dict_define d WHERE d.id = ?")
                .param(user.id()).query(String.class).single())
                .contains("\"type\":\"CUSTOM\"").contains("\"prefix\":1").contains("\"suffix\":2");
        assertThat(jdbc.sql("SELECT COUNT(*) FROM dict_define WHERE id = ? AND storage_encrypted = 0 "
                        + "AND display_encrypted = 1")
                .param(user.id()).query(Integer.class).single()).isEqualTo(1);

        repository.upsertValue(user.id(), 9L, "first", 300L);
        Long firstRowId = jdbc.sql("SELECT id FROM dict_value WHERE dict_id = ? AND target_id = ?")
                .param(user.id()).param(9L).query(Long.class).single();
        repository.upsertValue(user.id(), 9L, "second", 400L);
        assertThat(jdbc.sql("SELECT COUNT(*) FROM dict_value WHERE dict_id = ? AND target_id = ?")
                .param(user.id()).param(9L).query(Integer.class).single()).isEqualTo(1);
        assertThat(jdbc.sql("SELECT id FROM dict_value WHERE dict_id = ? AND target_id = ?")
                .param(user.id()).param(9L).query(Long.class).single()).isEqualTo(firstRowId);
        assertThat(jdbc.sql("SELECT target_value FROM dict_value WHERE dict_id = ? AND target_id = ?")
                .param(user.id()).param(9L).query(String.class).single()).isEqualTo("second");
        repository.upsertValue(user.id(), 10L, "other", 401L);
        repository.upsertValue(level.id(), 9L, "list-value", 402L);

        Map<Long, Map<Long, String>> listed = repository.listValues(
                List.of(user.id(), level.id()), List.of(9L, 10L));
        assertThat(listed.get(9L)).containsEntry(user.id(), "second").containsEntry(level.id(), "list-value");
        assertThat(listed.get(10L)).containsEntry(user.id(), "other");
        assertThat(repository.findValue(user.id(), 9L)).isEqualTo("second");
        assertThat(repository.findValue(user.id(), 999L)).isNull();

        repository.deleteValue(user.id(), 9L);
        assertThat(repository.findValue(user.id(), 9L)).isNull();
        repository.upsertValue(user.id(), 9L, "again", 500L);
        repository.deleteValuesByTarget(9L);
        assertThat(repository.findValue(user.id(), 9L)).isNull();
        assertThat(repository.findValue(level.id(), 9L)).isNull();
        assertThat(repository.findValue(user.id(), 10L)).isEqualTo("other");
        repository.deleteValuesByDict(user.id());
        assertThat(repository.findValue(user.id(), 10L)).isNull();

        repository.deleteDefinition(user.id());
        assertThat(repository.findDefinition(user.id())).isEmpty();
        repository.deleteDefinition(level.id());
        assertThat(repository.findDefinition(level.id())).isEmpty();
        assertThat(repository.findDefinition(dept.id()).orElseThrow().code()).isEqualTo("category");
    }

    @Test
    void dataDictionarySeedBlockIsPresentAndIdempotent() throws IOException {
        MybatisTestSupport.Context context = MybatisTestSupport.mysql(
                DictDefineMapper.class, DictValueMapper.class);
        JdbcClient jdbc = context.jdbcClient();

        assertSeedRows(jdbc);

        String seed = readClassPath("relation/sql/data.sql")
                .replace("__IH_SEED_ADMIN_CLIENT_SECRET__", "test-admin-client-secret")
                .replace("__IH_SEED_PORTAL_CLIENT_SECRET__", "test-portal-client-secret");
        new ResourceDatabasePopulator(new ByteArrayResource(seed.getBytes(StandardCharsets.UTF_8)))
                .execute(context.dataSource());
        assertSeedRows(jdbc);
    }

    private static void assertSeedRows(JdbcClient jdbc) {
        assertThat(jdbc.sql("SELECT COUNT(*) FROM authz_function WHERE id = 10016 AND code = 'data-dictionary'")
                .query(Integer.class).single()).isEqualTo(1);
        assertThat(jdbc.sql("SELECT COUNT(*) FROM authz_menu WHERE code IN "
                        + "('settings-dictionary','settings-dictionary.create',"
                        + "'settings-dictionary.update','settings-dictionary.delete')")
                .query(Integer.class).single()).isEqualTo(4);
        assertThat(jdbc.sql("SELECT COUNT(*) FROM authz_menu WHERE id = 10076 AND parent_id = 10006 "
                        + "AND path = '/settings/dictionary' AND sort_order = 4")
                .query(Integer.class).single()).isEqualTo(1);
        assertThat(jdbc.sql("SELECT COUNT(*) FROM authz_function_grant WHERE function_id = 10016")
                .query(Integer.class).single()).isEqualTo(3);
        assertThat(jdbc.sql("SELECT operation_code FROM authz_function_grant "
                        + "WHERE function_id = 10016 AND subject = 'ROLE:identity-hub:platform-admin'")
                .query(String.class).single()).isEqualTo("*");
        assertThat(jdbc.sql("SELECT operation_code FROM authz_function_grant "
                        + "WHERE function_id = 10016 AND subject = 'ROLE:identity-hub:hr-admin'")
                .query(String.class).single()).isEqualTo("*");
        assertThat(jdbc.sql("SELECT operation_code FROM authz_function_grant "
                        + "WHERE function_id = 10016 AND subject = 'ROLE:identity-hub:permission-admin'")
                .query(String.class).single()).isEqualTo("read");
        assertThat(jdbc.sql("SELECT COUNT(*) FROM authz_function_grant WHERE function_id = 10016 "
                        + "AND subject IN ('ROLE:identity-hub:audit-admin','ROLE:identity-hub:plugin-admin')")
                .query(Integer.class).single()).isZero();
        assertThat(jdbc.sql("SELECT COUNT(*) FROM seed_state WHERE seed_key = 'builtin-data-dictionary-v1'")
                .query(Integer.class).single()).isEqualTo(1);
    }

    private static String readClassPath(String path) throws IOException {
        try (InputStream in = new ClassPathResource(path).getInputStream()) {
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        }
    }
}
