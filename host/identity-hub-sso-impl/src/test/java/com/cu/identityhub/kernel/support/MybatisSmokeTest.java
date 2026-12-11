package com.cu.identityhub.kernel.support;

import com.cu.identityhub.test.support.MybatisTestSupport;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 验证 identity-hub-sso-impl 的 MyBatis 测试上下文能在 MySQL 上执行查询。
 *
 * @author kewen
 * @since 2026-12-09
 */
class MybatisSmokeTest {

    @TempDir
    Path tempDir;

    @Test
    void executesMapperQueryAgainstMySql() {
        MybatisTestSupport.Context context = MybatisTestSupport.mysql(SmokeMapper.class);

        assertThat(context.mapper(SmokeMapper.class).selectOne()).isEqualTo(1);
    }
}
