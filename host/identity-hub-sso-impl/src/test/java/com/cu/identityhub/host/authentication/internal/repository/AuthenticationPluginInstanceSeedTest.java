package com.cu.identityhub.host.authentication.internal.repository;

import com.cu.identityhub.plugin.authentication.saml.SamlPluginConfig;
import com.cu.identityhub.plugin.authentication.smscode.SmsCodePluginConfig;
import com.cu.identityhub.test.support.MySqlTestSchema;
import org.junit.jupiter.api.Test;
import org.springframework.core.io.ClassPathResource;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.datasource.init.ResourceDatabasePopulator;

import javax.sql.DataSource;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 验证认证源种子只执行一次：删除种子实例后再次执行 data.sql，不会被重新插入。
 */
class AuthenticationPluginInstanceSeedTest {

    @Test
    void doesNotResurrectDeletedSeedInstance() {
        try (MySqlTestSchema schema = MySqlTestSchema.createWithSampleData()) {
            DataSource dataSource = schema.dataSource();
            JdbcClient jdbcClient = JdbcClient.create(dataSource);

            runScripts(dataSource, "relation/sql/data.sql", "sample/sample-data.sql");

            assertThat(countByInstanceId(jdbcClient, "password")).isEqualTo(1);
            assertThat(countByInstanceId(jdbcClient, "oidc")).isEqualTo(1);
            assertThat(countByInstanceId(jdbcClient, "email-code")).isEqualTo(1);
            assertThat(countByInstanceId(jdbcClient, "saml")).isEqualTo(1);
            assertThat(countByInstanceId(jdbcClient, "sms-code")).isEqualTo(1);
            assertThat(countByInstanceId(jdbcClient, "email-code-notification")).isEqualTo(1);
            assertThat(countSeedMarker(jdbcClient, "auth-instances-v1")).isEqualTo(1);
            assertThat(countSeedMarker(jdbcClient, "auth-instances-sample-v1")).isEqualTo(1);
            assertThat(countSeedMarker(jdbcClient, "auth-instances-sample-v2")).isEqualTo(1);

            String samlAttributes = jdbcClient.sql("""
                            SELECT auth_plugin_attributes FROM authentication_plugin_instance
                            WHERE authentication_plugin_instance_id = 'saml'
                            """)
                    .query(String.class).single();
            SamlPluginConfig samlConfig = SamlPluginConfig.fromJson(samlAttributes);
            assertThat(samlConfig.getIdpEntityId()).isEqualTo("idp-demo3");
            assertThat(samlConfig.getIdpSsoUrl()).isEqualTo("http://localhost:9010/saml/sso");
            assertThat(samlConfig.getSpEntityId()).isEqualTo("identity-hub-sp");
            assertThat(samlConfig.getAcsUrl())
                    .isEqualTo("http://localhost:9001/api/bff/v2.0/public/authenticate/saml/callback");
            assertThat(samlConfig.getIdpCertificate()).isNotNull();

            String emailAttributes = jdbcClient.sql("""
                            SELECT auth_plugin_attributes FROM authentication_plugin_instance
                            WHERE authentication_plugin_instance_id = 'email-code'
                            """)
                    .query(String.class).single();
            assertThat(emailAttributes).contains("\"deliveryMode\":\"own\"");
            assertThat(jdbcClient.sql("""
                            SELECT enabled FROM authentication_plugin_instance
                            WHERE authentication_plugin_instance_id = 'email-code'
                            """)
                    .query(Integer.class).single())
                    .as("sample email is disabled until sample/config.properties enables it")
                    .isZero();

            String smsAttributes = jdbcClient.sql("""
                            SELECT auth_plugin_attributes FROM authentication_plugin_instance
                            WHERE authentication_plugin_instance_id = 'sms-code'
                            """)
                    .query(String.class).single();
            SmsCodePluginConfig smsConfig = SmsCodePluginConfig.fromJson(smsAttributes);
            assertThat(smsConfig.getDeliveryMode()).isEqualTo(SmsCodePluginConfig.DeliveryMode.OWN);
            assertThat(smsConfig.getProvider()).isEqualTo("mock");
            assertThat(smsConfig.getPhoneRegion()).isEqualTo("CN");
            assertThat(smsConfig.getMaxPerPhonePerDay()).isEqualTo(5);
            assertThat(smsConfig.getDailySendLimit()).isEqualTo(50);

            jdbcClient.sql("DELETE FROM authentication_plugin_instance WHERE authentication_plugin_instance_id = 'password'")
                    .update();
            runScripts(dataSource, "relation/sql/data.sql", "sample/sample-data.sql");

            assertThat(countByInstanceId(jdbcClient, "password")).isZero();
            assertThat(countByInstanceId(jdbcClient, "oidc")).isEqualTo(1);
            assertThat(countByInstanceId(jdbcClient, "saml")).isEqualTo(1);
            assertThat(countByInstanceId(jdbcClient, "sms-code")).isEqualTo(1);

            jdbcClient.sql("DELETE FROM authentication_plugin_instance WHERE authentication_plugin_instance_id = 'sms-code'")
                    .update();
            runScripts(dataSource, "relation/sql/data.sql", "sample/sample-data.sql");

            assertThat(countByInstanceId(jdbcClient, "sms-code")).isZero();
        }
    }

    private void runScripts(DataSource dataSource, String... locations) {
        ClassPathResource[] resources = new ClassPathResource[locations.length];
        for (int i = 0; i < locations.length; i++) {
            resources[i] = new ClassPathResource(locations[i]);
        }
        new ResourceDatabasePopulator(resources).execute(dataSource);
    }

    private int countByInstanceId(JdbcClient jdbcClient, String instanceId) {
        return jdbcClient.sql("SELECT COUNT(*) FROM authentication_plugin_instance WHERE authentication_plugin_instance_id = :id")
                .param("id", instanceId)
                .query(Integer.class)
                .single();
    }

    private int countSeedMarker(JdbcClient jdbcClient, String seedKey) {
        return jdbcClient.sql("SELECT COUNT(*) FROM seed_state WHERE seed_key = :seedKey")
                .param("seedKey", seedKey)
                .query(Integer.class)
                .single();
    }
}
