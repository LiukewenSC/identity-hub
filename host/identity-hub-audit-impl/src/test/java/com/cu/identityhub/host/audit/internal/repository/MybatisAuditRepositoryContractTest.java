package com.cu.identityhub.host.audit.internal.repository;

import com.cu.identityhub.host.audit.internal.config.AuditProperties;
import com.cu.identityhub.host.audit.internal.config.AuditRepositoryProvider;
import com.cu.identityhub.host.audit.internal.repository.mapper.AuditEventMapper;
import com.cu.identityhub.test.support.MybatisTestSupport;
import org.junit.jupiter.api.BeforeAll;

/**
 * 使用真实 MySQL 测试 schema 运行审计仓储共享契约。
 *
 * @author kewen
 * @since 2026-12-14
 */
class MybatisAuditRepositoryContractTest extends AuditRepositoryContractTest {

    /** 测试 MyBatis 上下文。 */
    private static MybatisTestSupport.Context context;

    /** 被测存储。 */
    private static AuditRepository repository;

    @BeforeAll
    static void setUp() {
        context = MybatisTestSupport.mysql(AuditEventMapper.class);
        AuditProperties properties = new AuditProperties();
        properties.setRepository(AuditRepositoryProvider.MYSQL);
        properties.getRetention().setBatchSize(2);
        properties.getRetention().setMaxBatchesPerRun(10);
        repository = new MybatisAuditRepository(context.mapper(AuditEventMapper.class), properties);
    }

    @Override
    protected AuditRepository repository() {
        return repository;
    }

    @Override
    protected void reset() {
        context.jdbcClient().sql("DELETE FROM audit_event").update();
    }
}
