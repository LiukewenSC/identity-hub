package com.cu.sso.user.directory.internal;

import com.cu.sso.user.directory.internal.entity.UdUserEntity;
import com.cu.sso.user.directory.internal.mapper.UdUserMapper;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 验证 SQLite 下 ud_user 自增主键能回填到实体。
 *
 * @author kewen
 * @since 2026-12-09
 */
class UdUserMapperGeneratedKeyTest {

    @TempDir
    Path tempDir;

    @Test
    void insertsUserAndBackfillsGeneratedId() {
        MybatisTestSupport.Context context = context();
        UdUserMapper mapper = context.mapper(UdUserMapper.class);

        UdUserEntity entity = new UdUserEntity();
        entity.setEmployeeNo("E9001");
        entity.setUsername("generated-key");
        entity.setName("Generated Key");
        entity.setEnabled(true);
        entity.setCreateTime(1L);
        entity.setUpdateTime(1L);

        assertThat(mapper.insert(entity)).isEqualTo(1);
        assertThat(entity.getId()).isNotNull();
        assertThat(mapper.selectById(entity.getId())).isNotNull()
                .extracting(UdUserEntity::getUsername)
                .isEqualTo("generated-key");
    }

    private MybatisTestSupport.Context context() {
        try {
            Path database = Files.createTempFile(tempDir, "ud-generated-key", ".db");
            return MybatisTestSupport.sqlite(database, UdUserMapper.class);
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }
}
