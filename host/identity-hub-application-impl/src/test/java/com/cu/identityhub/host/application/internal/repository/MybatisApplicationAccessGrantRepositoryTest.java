package com.cu.identityhub.host.application.internal.repository;

import com.cu.identityhub.host.application.domain.ApplicationAccessGrantBo;
import com.cu.identityhub.host.application.internal.repository.mybatis.mapper.ApplicationAccessGrantMapper;
import com.cu.identityhub.test.support.MybatisTestSupport;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.simple.JdbcClient;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 验证应用准入行仓储的批量按实例集合查询与单查排序口径一致、空集合短路。
 *
 * @author kewen
 * @since 2026-12-16
 */
class MybatisApplicationAccessGrantRepositoryTest {

    @Test
    void listsByInstanceIdsGroupedInStableOrderAndShortCircuitsEmpty() {
        MybatisTestSupport.Context context = MybatisTestSupport.mysql(ApplicationAccessGrantMapper.class);
        JdbcClient jdbcClient = context.jdbcClient();
        jdbcClient.sql("DELETE FROM application_access_grant").update();
        insertRow(jdbcClient, 10001, "app-a", "USER:E0002");
        insertRow(jdbcClient, 10002, "app-a", "DEPT:D001");
        insertRow(jdbcClient, 10003, "app-b", "USER:E0001");
        insertRow(jdbcClient, 10004, "app-other", "USER:E0009");

        MybatisApplicationAccessGrantRepository repository = new MybatisApplicationAccessGrantRepository(
                context.mapper(ApplicationAccessGrantMapper.class));

        // 批量结果按实例与表达式升序：同一实例内顺序与单查一致，集合外实例不出现。
        assertThat(repository.listByInstanceIds(List.of("app-b", "app-a")))
                .extracting(grant -> grant.getApplicationPluginInstanceId() + "=" + grant.getSubject())
                .containsExactly("app-a=DEPT:D001", "app-a=USER:E0002", "app-b=USER:E0001");
        assertThat(repository.listByInstanceId("app-a"))
                .extracting(ApplicationAccessGrantBo::getSubject)
                .containsExactly("DEPT:D001", "USER:E0002");

        // 空集合短路：直接空结果，不查库。
        assertThat(repository.listByInstanceIds(List.of())).isEmpty();
        assertThat(repository.listByInstanceIds(null)).isEmpty();
    }

    private void insertRow(JdbcClient jdbcClient, long id, String instanceId, String subject) {
        jdbcClient.sql("""
                        INSERT INTO application_access_grant
                          (id, application_plugin_instance_id, subject, create_time, update_time)
                        VALUES (:id, :instanceId, :subject, 1700000000000, 1700000000000)
                        """)
                .param("id", id)
                .param("instanceId", instanceId)
                .param("subject", subject)
                .update();
    }
}
