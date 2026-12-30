package com.cu.identityhub.kernel.architecture;

import org.junit.jupiter.api.Test;
import org.springframework.core.io.ClassPathResource;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 校验中央数据库脚本是否符合基线：bigint 主键、毫秒审计时间、
 * 无外键、无 UUID 标识、无自增主键，以及种子 ID 区段。
 *
 * @author kewen
 * @since 2026-12-09
 */
class DatabaseSchemaConventionTest {

    private static final Pattern TABLE_PATTERN = Pattern.compile(
            "CREATE TABLE IF NOT EXISTS\\s+(\\w+)\\s*\\((.*?)\\)\\s*ENGINE=",
            Pattern.DOTALL);

    private static final Pattern SEED_ID_PATTERN = Pattern.compile(
            "INSERT IGNORE INTO\\s+(\\w+)\\s*\\([^)]*\\)\\s*SELECT\\s+(\\d+),",
            Pattern.DOTALL);

    @Test
    void schemaUsesBigintPrimaryKeysAndAuditColumns() throws IOException {
        String schema = read("relation/sql/schema.sql");
        Matcher matcher = TABLE_PATTERN.matcher(schema);
        Set<String> tables = new LinkedHashSet<>();

        while (matcher.find()) {
            String table = matcher.group(1);
            String body = matcher.group(2);
            tables.add(table);
            assertThat(body)
                    .as("table %s must use a bigint id primary key", table)
                    .containsPattern("(?s)\\bid\\s+BIGINT\\s+NOT NULL");
            assertThat(body)
                    .as("table %s must declare primary key on id", table)
                    .contains("PRIMARY KEY (id)");
            assertThat(body)
                    .as("table %s must contain create_time", table)
                    .containsPattern("(?s)\\bcreate_time\\s+BIGINT\\s+NOT NULL");
            assertThat(body)
                    .as("table %s must contain update_time", table)
                    .containsPattern("(?s)\\bupdate_time\\s+BIGINT\\s+NOT NULL");
            assertThat(body)
                    .as("table %s must not use foreign keys", table)
                    .doesNotContainIgnoringCase("FOREIGN KEY")
                    .doesNotContainIgnoringCase("REFERENCES");
            assertThat(body)
                    .as("table %s must not use auto increment", table)
                    .doesNotContainIgnoringCase("AUTO_INCREMENT");
            assertThat(body)
                    .as("table %s must not use uuid identifiers", table)
                    .doesNotContainIgnoringCase("_uuid");
        }

        assertThat(tables).containsExactlyInAnyOrder(
                "application_plugin_instance",
                "authentication_plugin_instance",
                "seed_state",
                "notification_plugin_instance",
                "notification_setting",
                "ud_user",
                "ud_user_credential",
                "ud_dept",
                "ud_user_dept",
                "ud_setting",
                "plugin_state",
                "authz_permission_system",
                "authz_role",
                "authz_user_role",
                "authz_function",
                "authz_function_grant",
                "authz_menu",
                "application_access_grant",
                "audit_event",
                "file_object",
                "file_blob",
                "dict_define",
                "dict_value");
    }

    @Test
    void schemaDoesNotUseTextDefaults() throws IOException {
        String schema = read("relation/sql/schema.sql");

        assertThat(schema)
                .as("TEXT columns must not declare defaults on MySQL")
                .doesNotContainIgnoringCase("TEXT NOT NULL DEFAULT");
    }

    @Test
    void seedIdsStartAtBaseAndSampleSegments() throws IOException {
        Map<String, List<Long>> base = seedIds("relation/sql/data.sql");
        Map<String, List<Long>> sample = seedIds("sample/sample-data.sql");

        assertThat(base).containsKeys("application_plugin_instance", "authentication_plugin_instance",
                "ud_user", "ud_user_credential", "ud_user_dept", "authz_permission_system",
                "authz_role", "authz_user_role", "application_access_grant", "seed_state");
        assertThat(sample).isNotEmpty();

        Set<String> tables = new LinkedHashSet<>(base.keySet());
        tables.addAll(sample.keySet());
        for (String table : tables) {
            List<Long> baseIds = base.getOrDefault(table, List.of());
            List<Long> sampleIds = sample.getOrDefault(table, List.of());
            List<Long> all = new ArrayList<>(baseIds);
            all.addAll(sampleIds);

            assertThat(all).as("table %s seed ids must be unique", table).doesNotHaveDuplicates();
            assertThat(baseIds).as("table %s base seed ids must be 0 or inside 10000-99999", table)
                    .allMatch(id -> id == 0L || (id >= 10_000L && id <= 99_999L));
            assertThat(sampleIds).as("table %s sample seed ids must start at 100001 segment", table)
                    .allMatch(id -> id >= 100_001L);

            List<Long> nonRootBase = baseIds.stream().filter(id -> id != 0L).toList();
            if (!nonRootBase.isEmpty()) {
                assertThat(Collections.min(nonRootBase)).as("table %s first non-root base seed id", table)
                        .isEqualTo(10_001L);
            }
            if (!sampleIds.isEmpty()) {
                assertThat(Collections.min(sampleIds)).as("table %s first sample seed id", table)
                        .isEqualTo(100_001L);
            }

            if (!baseIds.isEmpty() && !sampleIds.isEmpty()) {
                assertThat(Collections.max(baseIds)).as("table %s sample ids must not reuse base segment", table)
                        .isLessThan(Collections.min(sampleIds));
            }
        }

        assertThat(base.get("ud_dept")).as("base only seeds root department").containsExactly(0L);
        assertThat(base.get("ud_user")).as("base only seeds admin").containsExactly(10_001L);
        assertThat(sample.values().stream().mapToInt(List::size).sum())
                .as("sample script must contain demo inserts").isGreaterThan(10);
        assertThat(read("relation/sql/data.sql"))
                .as("root department must use id=0 and parent_id=NULL")
                .containsPattern("(?s)SELECT 0, 'ROOT'.*?NULL");
    }

    private Map<String, List<Long>> seedIds(String location) throws IOException {
        Matcher matcher = SEED_ID_PATTERN.matcher(read(location));
        Map<String, List<Long>> ids = new LinkedHashMap<>();
        while (matcher.find()) {
            ids.computeIfAbsent(matcher.group(1), key -> new ArrayList<>())
                    .add(Long.parseLong(matcher.group(2)));
        }
        return ids;
    }

    private String read(String location) throws IOException {
        return new ClassPathResource(location).getContentAsString(StandardCharsets.UTF_8);
    }
}
