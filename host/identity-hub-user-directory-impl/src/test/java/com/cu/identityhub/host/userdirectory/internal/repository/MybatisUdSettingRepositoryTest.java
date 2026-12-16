package com.cu.identityhub.host.userdirectory.internal.repository;

import com.baomidou.mybatisplus.core.incrementer.IdentifierGenerator;
import com.cu.identityhub.core.id.SnowflakeIdGenerator;
import com.cu.identityhub.host.userdirectory.internal.MybatisTestSupport;
import com.cu.identityhub.host.userdirectory.internal.mapper.UdSettingMapper;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 验证 ud_setting 通用配置仓储的插入、覆盖更新与按键删除。
 *
 * @author kewen
 * @since 2026-12-12
 */
class MybatisUdSettingRepositoryTest {

    private static final SnowflakeIdGenerator ID_GENERATOR = new SnowflakeIdGenerator(1, 1);
    private static final IdentifierGenerator IDENTIFIER_GENERATOR = entity -> ID_GENERATOR.nextId();

    @Test
    void upsertsFindsAndDeletesValueByKey() {
        MybatisUdSettingRepository repository = repository();

        repository.upsertValue("user.password.regex", ".{6,}");
        assertThat(repository.findValue("user.password.regex")).contains(".{6,}");

        repository.upsertValue("user.password.regex", ".{8,}");
        assertThat(repository.findValue("user.password.regex")).contains(".{8,}");

        repository.deleteValue("user.password.regex");
        assertThat(repository.findValue("user.password.regex")).isEmpty();
    }

    @Test
    void sameKeyKeepsSingleRowAfterRepeatedUpsert() {
        MybatisTestSupport.Context context = MybatisTestSupport.mysql(UdSettingMapper.class);
        MybatisUdSettingRepository repository = new MybatisUdSettingRepository(
                context.mapper(UdSettingMapper.class), IDENTIFIER_GENERATOR);

        repository.upsertValue("user.lock.maxFailures", "5");
        repository.upsertValue("user.lock.maxFailures", "3");

        Long count = context.jdbcClient()
                .sql("SELECT COUNT(*) FROM ud_setting WHERE setting_key = :key")
                .param("key", "user.lock.maxFailures")
                .query(Long.class)
                .single();
        assertThat(count).isEqualTo(1L);
        assertThat(repository.findValue("user.lock.maxFailures")).contains("3");
    }

    private MybatisUdSettingRepository repository() {
        MybatisTestSupport.Context context = MybatisTestSupport.mysql(UdSettingMapper.class);
        return new MybatisUdSettingRepository(context.mapper(UdSettingMapper.class), IDENTIFIER_GENERATOR);
    }
}
