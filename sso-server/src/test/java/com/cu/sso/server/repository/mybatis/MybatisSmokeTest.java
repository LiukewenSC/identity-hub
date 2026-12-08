package com.cu.sso.server.repository.mybatis;

import com.cu.sso.server.repository.MybatisTestSupport;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 验证 sso-server 的 MyBatis 测试上下文能在 SQLite 上执行查询。
 *
 * @author kewen
 * @since 2026-12-09
 */
class MybatisSmokeTest {

    @TempDir
    Path tempDir;

    @Test
    void executesMapperQueryAgainstSqlite() {
        MybatisTestSupport.Context context = MybatisTestSupport.sqlite(
                tempDir.resolve("smoke.db"), SmokeMapper.class);

        assertThat(context.mapper(SmokeMapper.class).selectOne()).isEqualTo(1);
    }
}
