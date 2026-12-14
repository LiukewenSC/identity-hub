package com.cu.identityhub.kernel.architecture;

import org.junit.jupiter.api.Test;
import org.springframework.core.io.ClassPathResource;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashSet;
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

    private static final Pattern SEED_ID_PATTERN = Pattern.compile("(?m)^SELECT\\s+(\\d+),");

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
                "audit_event");
    }

    @Test
    void schemaDoesNotUseTextDefaults() throws IOException {
        String schema = read("relation/sql/schema.sql");

        assertThat(schema)
                .as("TEXT columns must not declare defaults on MySQL")
                .doesNotContainIgnoringCase("TEXT NOT NULL DEFAULT");
    }

    @Test
    void seedIdsUseReservedRangeExceptRootDepartment() throws IOException {
        String data = read("relation/sql/data.sql");
        Matcher matcher = SEED_ID_PATTERN.matcher(data);
        int seedCount = 0;

        while (matcher.find()) {
            long id = Long.parseLong(matcher.group(1));
            seedCount++;
            assertThat(id == 0L || (id >= 10_000L && id <= 99_999L))
                    .as("seed id %s must be 0 or inside 10000-99999", id)
                    .isTrue();
        }

        assertThat(seedCount).as("seed script must contain fixed id inserts").isGreaterThan(10);
        assertThat(data)
                .as("root department must use id=0 and parent_id=NULL")
                .containsPattern("(?s)SELECT 0, 'ROOT'.*?NULL");
    }

    private String read(String location) throws IOException {
        return new ClassPathResource(location).getContentAsString(StandardCharsets.UTF_8);
    }
}
