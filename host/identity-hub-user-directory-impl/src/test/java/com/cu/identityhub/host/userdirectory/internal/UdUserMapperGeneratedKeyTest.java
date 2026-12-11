package com.cu.identityhub.host.userdirectory.internal;

import com.cu.identityhub.host.userdirectory.internal.entity.UdUserEntity;
import com.cu.identityhub.host.userdirectory.internal.mapper.UdUserMapper;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 验证 MySQL 下 ud_user 雪花主键能回填到实体。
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
            return MybatisTestSupport.mysql(UdUserMapper.class);
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }
}
