package com.cu.identityhub.kernel.config;

import com.cu.identityhub.kernel.authentication.config.DataInitializer;

import com.cu.identityhub.test.support.MybatisTestSupport;
import com.cu.identityhub.host.authentication.internal.repository.MybatisAuthenticationPluginInstanceRepository;
import com.cu.identityhub.host.authentication.internal.service.DefaultAuthenticationSourceManagementService;
import com.cu.identityhub.host.authentication.internal.repository.mybatis.mapper.AuthenticationPluginInstanceMapper;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.jdbc.core.simple.JdbcClient;

import java.nio.file.Files;
import java.nio.file.Path;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 验证启动数据初始化的幂等性与本地密钥注入。
 *
 * @author kewen
 * @since 2026-12-05
 */
class DataInitializerTest {

    @TempDir
    Path tempDir;

    @Test
    void injectsLocalOidcClientSecretOnce() throws Exception {
        Path database = Files.createTempFile(tempDir, "data-initializer", ".db");
        MybatisTestSupport.Context context = MybatisTestSupport.mysql(AuthenticationPluginInstanceMapper.class);
        JdbcClient jdbcClient = context.jdbcClient();
        Path secretFile = tempDir.resolve("oidc-client-secret.txt");
        Files.writeString(secretFile, "local-secret\n");

        AppProperties properties = new AppProperties();
        properties.setOidcClientSecretFile(secretFile.toString());
        DataInitializer initializer = createInitializer(context, properties);
        initializer.run();
        String firstAttributes = jdbcClient.sql(
                        "SELECT auth_plugin_attributes FROM authentication_plugin_instance WHERE authentication_plugin_instance_id = 'oidc'")
                .query(String.class).single();
        initializer.run();
        String secondAttributes = jdbcClient.sql(
                        "SELECT auth_plugin_attributes FROM authentication_plugin_instance WHERE authentication_plugin_instance_id = 'oidc'")
                .query(String.class).single();

        assertThat(firstAttributes).contains("\"clientSecret\":\"local-secret\"");
        assertThat(secondAttributes).isEqualTo(firstAttributes);
    }

    private DataInitializer createInitializer(MybatisTestSupport.Context context, AppProperties properties) {
        return new DataInitializer(
                new DefaultAuthenticationSourceManagementService(
                        new MybatisAuthenticationPluginInstanceRepository(
                                context.mapper(AuthenticationPluginInstanceMapper.class))),
                properties);
    }
}
