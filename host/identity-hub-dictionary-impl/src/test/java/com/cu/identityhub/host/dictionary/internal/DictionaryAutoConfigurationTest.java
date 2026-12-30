package com.cu.identityhub.host.dictionary.internal;

import com.baomidou.mybatisplus.autoconfigure.MybatisPlusAutoConfiguration;
import com.baomidou.mybatisplus.core.incrementer.IdentifierGenerator;
import com.cu.identityhub.core.id.SnowflakeIdGenerator;
import com.cu.identityhub.host.crypto.internal.CryptoAutoConfiguration;
import com.cu.identityhub.host.dictionary.CreateDictionaryDefinitionCommand;
import com.cu.identityhub.host.dictionary.DictionaryDefinitionService;
import com.cu.identityhub.host.dictionary.DictionaryDefinitionView;
import com.cu.identityhub.host.dictionary.DictionaryErrors;
import com.cu.identityhub.host.dictionary.DictionaryException;
import com.cu.identityhub.host.dictionary.DictionaryValueService;
import com.cu.identityhub.host.dictionary.DictionaryValueStrategy;
import com.cu.identityhub.host.dictionary.TextCipher;
import com.cu.identityhub.test.support.MySqlTestSchema;
import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.transaction.PlatformTransactionManager;
import tools.jackson.databind.ObjectMapper;

import javax.sql.DataSource;
import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.Collection;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * 验证数据字典自动装配：默认 Bean 注册、默认委托统一加密服务、缺少字典密钥时的失败关闭与自定义 Bean 接管。
 *
 * @author kewen
 * @since 2026-12-30
 */
class DictionaryAutoConfigurationTest {

    private static final String KEY = Base64.getEncoder().encodeToString(
            "0123456789abcdef0123456789abcdef".getBytes(StandardCharsets.UTF_8));

    @Test
    void registersDefaultsAndBacksOffForCustomBeans() {
        SnowflakeIdGenerator snowflake = new SnowflakeIdGenerator(1, 1);
        try (MySqlTestSchema schema = MySqlTestSchema.createSchemaOnly()) {
            DataSource dataSource = schema.dataSource();
            ApplicationContextRunner runner = new ApplicationContextRunner()
                    .withBean(SnowflakeIdGenerator.class, () -> snowflake)
                    .withBean(IdentifierGenerator.class, () -> entity -> snowflake.nextId())
                    .withBean(DataSource.class, () -> dataSource)
                    .withBean(JdbcClient.class, () -> JdbcClient.create(dataSource))
                    .withBean(PlatformTransactionManager.class, () -> new DataSourceTransactionManager(dataSource))
                    .withBean(ObjectMapper.class, ObjectMapper::new)
                    .withConfiguration(AutoConfigurations.of(
                            MybatisPlusAutoConfiguration.class,
                            CryptoAutoConfiguration.class,
                            DictionaryAutoConfiguration.class));

            runner.withPropertyValues(validProperties()).run(context -> {
                assertThat(context.getStartupFailure()).isNull();
                assertThat(context).hasSingleBean(DictionaryDefinitionService.class);
                assertThat(context).hasSingleBean(DictionaryValueService.class);
                assertThat(context).hasSingleBean(TextCipher.class);
                TextCipher cipher = context.getBean(TextCipher.class);
                assertThat(cipher).isInstanceOf(CryptoTextCipher.class);
                String encrypted = cipher.encrypt("secret");
                assertThat(encrypted).startsWith("ihc1.AES_256_GCM.dictionary.dict-v1.");
                assertThat(cipher.decrypt(encrypted)).isEqualTo("secret");

                DictionaryValueService values = context.getBean(DictionaryValueService.class);
                assertThat(values.supportsType("USER")).isTrue();
                assertThat(values.supportsType("TEAM")).isFalse();
                DictionaryDefinitionService definitions = context.getBean(DictionaryDefinitionService.class);
                assertThat(definitions.list(null)).isEmpty();
            });

            runner.withPropertyValues(
                            "mybatis-plus.global-config.banner=false",
                            "identity-hub.crypto.symmetric.keys.dictionary.algorithm=AES_256_GCM",
                            "identity-hub.crypto.symmetric.keys.dictionary.active-key-id=dict-v1",
                            "identity-hub.crypto.symmetric.keys.dictionary.required=false")
                    .run(context -> {
                        assertThat(context.getStartupFailure()).isNull();
                        TextCipher cipher = context.getBean(TextCipher.class);
                        assertThat(cipher).isInstanceOf(CryptoTextCipher.class);
                        assertThatThrownBy(() -> cipher.encrypt("secret"))
                                .isInstanceOf(DictionaryException.class)
                                .satisfies(error -> assertThat(((DictionaryException) error).getCode())
                                        .isEqualTo(DictionaryErrors.CIPHER_FAILED.code()));

                        DictionaryDefinitionService definitions = context.getBean(DictionaryDefinitionService.class);
                        DictionaryValueService values = context.getBean(DictionaryValueService.class);
                        DictionaryDefinitionView plain = definitions.create(new CreateDictionaryDefinitionCommand(
                                "USER", "plain", "Plain", "TEXT", 5, null, null, false, null, null));
                        values.replaceValues("USER", 1L, Map.of("plain", "abc"));
                        assertThat(values.mapValuesByTargets("USER", List.of(1L)).get(1L))
                                .containsEntry("plain", "abc");
                        assertThat(plain.encrypted()).isFalse();
                    });

            TextCipher customCipher = new TextCipher() {
                @Override
                public String encrypt(String plaintext) {
                    return "custom:" + plaintext;
                }

                @Override
                public String decrypt(String ciphertext) {
                    return ciphertext.substring("custom:".length());
                }
            };
            DictionaryValueStrategy customStrategy = new DictionaryValueStrategy() {
                @Override
                public boolean supports(String type) {
                    return "TEAM".equals(type);
                }

                @Override
                public Map<Long, Map<Long, String>> listValues(Collection<Long> dictIds,
                                                               Collection<Long> targetIds) {
                    return Map.of();
                }

                @Override
                public String getValue(Long dictId, Long targetId) {
                    return null;
                }

                @Override
                public void save(Long dictId, Long targetId, String value) {
                }

                @Override
                public void delete(Long dictId, Long targetId) {
                }

                @Override
                public void deleteByDict(Long dictId) {
                }

                @Override
                public void deleteByTarget(Long targetId) {
                }
            };

            runner.withPropertyValues(validProperties())
                    .withBean(TextCipher.class, () -> customCipher)
                    .withBean(DictionaryValueStrategy.class, () -> customStrategy)
                    .run(context -> {
                        assertThat(context.getBean(TextCipher.class)).isSameAs(customCipher);
                        assertThat(context.getBean(TextCipher.class).encrypt("value")).isEqualTo("custom:value");
                        assertThat(context.getBean(DictionaryValueService.class).supportsType("TEAM")).isTrue();
                        assertThat(context.getBean(DictionaryValueService.class).supportsType("USER")).isTrue();
                    });
        }
    }

    private String[] validProperties() {
        return new String[] {
                "mybatis-plus.global-config.banner=false",
                "identity-hub.crypto.symmetric.keys.dictionary.algorithm=AES_256_GCM",
                "identity-hub.crypto.symmetric.keys.dictionary.active-key-id=dict-v1",
                "identity-hub.crypto.symmetric.keys.dictionary.required=false",
                "identity-hub.crypto.symmetric.keys.dictionary.materials.dict-v1=" + KEY
        };
    }
}
