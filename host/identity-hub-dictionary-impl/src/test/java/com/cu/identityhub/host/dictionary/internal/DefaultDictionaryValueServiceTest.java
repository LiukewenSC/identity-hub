package com.cu.identityhub.host.dictionary.internal;

import com.cu.identityhub.host.crypto.CryptoErrors;
import com.cu.identityhub.host.crypto.CryptoException;
import com.cu.identityhub.host.crypto.SymmetricEncryptionService;
import com.cu.identityhub.host.dictionary.CreateDictionaryDefinitionCommand;
import com.cu.identityhub.host.dictionary.DictionaryDefinitionView;
import com.cu.identityhub.host.dictionary.DictionaryErrors;
import com.cu.identityhub.host.dictionary.DictionaryException;
import com.cu.identityhub.host.dictionary.DictionaryMaskConfig;
import com.cu.identityhub.host.dictionary.DictionaryOption;
import com.cu.identityhub.host.dictionary.DictionaryTypes;
import com.cu.identityhub.host.dictionary.DictionaryValueStrategy;
import com.cu.identityhub.host.dictionary.TextCipher;
import com.cu.identityhub.host.dictionary.internal.repository.DictionaryDefinitionUpdate;
import com.cu.identityhub.host.dictionary.internal.strategy.DictionaryTypeResolver;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.core.annotation.Order;

import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * 验证数据字典值服务的全量替换、默认值兜底、类型隔离、加密边界、展示脱敏、回写保护与策略分发优先级。
 *
 * @author kewen
 * @since 2026-12-30
 */
class DefaultDictionaryValueServiceTest {

    private InMemoryDictionaryRepository repository;
    private FakeTextCipher cipher;
    private DefaultDictionaryValueStrategy defaultStrategy;
    private DictionaryTypeResolver typeResolver;
    private DefaultDictionaryValueService service;
    private DefaultDictionaryDefinitionService definitionService;

    @BeforeEach
    void setUp() {
        repository = new InMemoryDictionaryRepository();
        cipher = new FakeTextCipher();
        typeResolver = TestDictionaryStrategies.typeResolver();
        defaultStrategy = new DefaultDictionaryValueStrategy(repository);
        service = new DefaultDictionaryValueService(
                repository, defaultStrategy, List.of(defaultStrategy), cipher, typeResolver);
        definitionService = new DefaultDictionaryDefinitionService(repository, service, cipher, typeResolver);
    }

    @Test
    void replaceHandlesNullEmptyFullReplaceBlankAndDefaultEquality() {
        DictionaryDefinitionView a = definitionService.create(command("USER", "a", "TEXT", 10, null,
                null, false, "def"));
        DictionaryDefinitionView b = definitionService.create(command("USER", "b", "NUMBER", null, "100",
                null, false, "10"));
        DictionaryDefinitionView c = definitionService.create(command("USER", "c", "BOOLEAN", null, null,
                null, false, null));

        service.replaceValues("USER", 1L, mapOf("a", "hello", "b", "010.0", "c", "true"));
        assertThat(repository.findValue(a.id(), 1L)).isEqualTo("hello");
        assertThat(repository.findValue(b.id(), 1L)).isNull();
        assertThat(repository.findValue(c.id(), 1L)).isEqualTo("true");
        assertThat(service.mapValuesByTargets("USER", List.of(1L)).get(1L))
                .containsEntry("a", "hello")
                .containsEntry("b", "10")
                .containsEntry("c", "true");

        service.replaceValues("USER", 1L, null);
        assertThat(repository.findValue(a.id(), 1L)).isEqualTo("hello");

        service.replaceValues("USER", 1L, mapOf("a", "   ", "c", "false"));
        assertThat(repository.findValue(a.id(), 1L)).isNull();
        assertThat(repository.findValue(c.id(), 1L)).isEqualTo("false");
        assertThat(service.mapValuesByTargets("USER", List.of(1L)).get(1L))
                .containsEntry("a", "def")
                .containsEntry("b", "10")
                .containsEntry("c", "false");

        service.replaceValues("USER", 1L, Map.of());
        assertThat(repository.valuesSnapshot()).isEmpty();
        assertThat(service.mapValuesByTargets("USER", List.of(1L)).get(1L))
                .containsEntry("a", "def")
                .containsEntry("b", "10")
                .doesNotContainKey("c");
    }

    @Test
    void rejectsUnknownCrossTypeAndInvalidValuesWithoutChangingStoredValues() {
        DictionaryDefinitionView userField = definitionService.create(command("USER", "user_field", "TEXT",
                5, null, null, false, null));
        definitionService.create(command("DEPT", "dept_field", "TEXT", 5, null, null, false, null));
        service.replaceValues("USER", 9L, mapOf("user_field", "ok"));

        for (Map<String, String> invalid : List.of(
                mapOf("unknown", "x"),
                mapOf("dept_field", "x"),
                mapOf("user_field", "toolong"),
                mapOf(" ", "x"),
                mapOf("", "x"))) {
            assertThatThrownBy(() -> service.replaceValues("USER", 9L, invalid))
                    .isInstanceOf(DictionaryException.class)
                    .satisfies(error -> assertThat(((DictionaryException) error).getCode())
                            .isEqualTo(DictionaryErrors.VALUE_INVALID.code()));
        }
        assertThat(repository.findValue(userField.id(), 9L)).isEqualTo("ok");

        assertThatThrownBy(() -> service.replaceValues("TEAM", 1L, Map.of()))
                .isInstanceOf(DictionaryException.class)
                .satisfies(error -> assertThat(((DictionaryException) error).getCode())
                        .isEqualTo(DictionaryErrors.TYPE_UNSUPPORTED.code()));
    }

    @Test
    void supportsBuiltInTypesAndReportsUnknownTypes() {
        assertThat(service.supportsType(DictionaryTypes.USER)).isTrue();
        assertThat(service.supportsType(DictionaryTypes.DEPT)).isTrue();
        assertThat(service.supportsType(DictionaryTypes.ROLE)).isTrue();
        assertThat(service.supportsType("TEAM")).isFalse();
        assertThat(service.supportsType(" ")).isFalse();
        assertThat(service.supportsType(null)).isFalse();
    }

    @Test
    void batchMapReturnsDefaultsWithoutWritingAndIsolatesTypes() {
        DictionaryDefinitionView a = definitionService.create(command("USER", "a", "TEXT", 5, null,
                null, false, "d"));
        DictionaryDefinitionView b = definitionService.create(command("USER", "b", "BOOLEAN", null,
                null, null, false, null));
        definitionService.create(command("DEPT", "dept_default", "TEXT", 5, null, null, false, "dv"));
        service.replaceValues("USER", 1L, mapOf("a", "x"));
        repository.upsertValue(b.id(), 2L, "   ", 1L);

        Map<Long, Map<String, String>> userValues = service.mapValuesByTargets("USER", List.of(1L, 2L, 3L));
        assertThat(userValues.get(1L)).containsExactly(Map.entry("a", "x"));
        assertThat(userValues.get(2L)).containsExactly(Map.entry("a", "d"));
        assertThat(userValues.get(3L)).containsExactly(Map.entry("a", "d"));
        assertThat(repository.findValue(a.id(), 2L)).isNull();
        assertThat(repository.findValue(a.id(), 3L)).isNull();

        assertThat(service.mapValuesByTargets("DEPT", List.of(1L)).get(1L))
                .containsExactly(Map.entry("dept_default", "dv"));
        assertThat(service.mapValuesByTargets("USER", List.of())).isEmpty();
    }

    @Test
    void encryptsStoredValuesAndDefaultsButReturnsPlaintext() {
        DictionaryDefinitionView secret = definitionService.create(command("USER", "secret", "TEXT", 10,
                null, null, true, "dflt"));
        assertThat(repository.findDefinition(secret.id()).orElseThrow().defaultValue()).isEqualTo("enc:dflt");

        service.replaceValues("USER", 1L, mapOf("secret", "plain"));
        assertThat(repository.findValue(secret.id(), 1L)).isEqualTo("enc:plain");
        assertThat(service.mapValuesByTargets("USER", List.of(1L)).get(1L))
                .containsEntry("secret", "plain");
        assertThat(service.mapValuesByTargets("USER", List.of(2L)).get(2L))
                .containsEntry("secret", "dflt");
        assertThat(repository.findValue(secret.id(), 2L)).isNull();

        service.replaceValues("USER", 1L, mapOf("secret", "dflt"));
        assertThat(repository.findValue(secret.id(), 1L)).isNull();
        assertThat(service.mapValuesByTargets("USER", List.of(1L)).get(1L))
                .containsEntry("secret", "dflt");

        repository.upsertValue(secret.id(), 3L, "corrupted", 1L);
        assertThatThrownBy(() -> service.mapValuesByTargets("USER", List.of(3L)))
                .isInstanceOf(DictionaryException.class)
                .satisfies(error -> assertThat(((DictionaryException) error).getCode())
                        .isEqualTo(DictionaryErrors.CIPHER_FAILED.code()));
    }

    @Test
    void failsClosedWhenCipherKeyIsMissingOnlyForEncryptedDefinitions() {
        InMemoryDictionaryRepository localRepository = new InMemoryDictionaryRepository();
        DefaultDictionaryValueStrategy localDefault = new DefaultDictionaryValueStrategy(localRepository);
        TextCipher missingKeyCipher = new CryptoTextCipher(new SymmetricEncryptionService() {
            @Override
            public String encryptText(String keyName, String plaintext) {
                throw new CryptoException(CryptoErrors.KEY_UNAVAILABLE, "key version is unavailable");
            }

            @Override
            public String decryptText(String keyName, String ciphertext) {
                throw new CryptoException(CryptoErrors.KEY_UNAVAILABLE, "key version is unavailable");
            }
        });
        DefaultDictionaryValueService missingKeyService = new DefaultDictionaryValueService(
                localRepository, localDefault, List.of(localDefault), missingKeyCipher, typeResolver);
        DefaultDictionaryDefinitionService localDefinitions = new DefaultDictionaryDefinitionService(
                localRepository, missingKeyService, missingKeyCipher, typeResolver);

        DictionaryDefinitionView plain = localDefinitions.create(command("USER", "plain", "TEXT", 5,
                null, null, false, null));
        missingKeyService.replaceValues("USER", 1L, mapOf("plain", "abc"));
        assertThat(missingKeyService.mapValuesByTargets("USER", List.of(1L)).get(1L))
                .containsEntry("plain", "abc");

        DictionaryDefinitionView encrypted = localDefinitions.create(command("USER", "secret", "TEXT", 5,
                null, null, true, null));
        assertThatThrownBy(() -> missingKeyService.replaceValues("USER", 1L, mapOf("secret", "abc")))
                .isInstanceOf(DictionaryException.class)
                .satisfies(error -> assertThat(((DictionaryException) error).getCode())
                        .isEqualTo(DictionaryErrors.CIPHER_FAILED.code()));
        assertThat(localRepository.findValue(encrypted.id(), 1L)).isNull();
        localRepository.updateDefinition(encrypted.id(), new DictionaryDefinitionUpdate(
                "secret", null, 5, null, null, false, null, "bad-cipher"), 2L);
        assertThatThrownBy(() -> localDefinitions.list("USER"))
                .isInstanceOf(DictionaryException.class)
                .satisfies(error -> assertThat(((DictionaryException) error).getCode())
                        .isEqualTo(DictionaryErrors.CIPHER_FAILED.code()));
    }

    @Test
    void displayEncryptionMasksReadsIncludingDefaultsAndStorageCiphertextAndFailsClosed() {
        DictionaryDefinitionView phone = definitionService.create(displayCommand(
                "USER", "phone", "TEXT", 20, false, true, new DictionaryMaskConfig("PHONE", null, null),
                "13800138000"));
        DictionaryDefinitionView secret = definitionService.create(displayCommand(
                "USER", "secret", "TEXT", 20, true, true, new DictionaryMaskConfig("CUSTOM", 1, 2),
                "abcde"));
        DictionaryDefinitionView plain = definitionService.create(command("USER", "plain", "TEXT", 20,
                null, null, true, "plain-default"));

        service.replaceValues("USER", 1L, mapOf("phone", "13900139000", "secret", "12345", "plain", "hello"));
        assertThat(repository.findValue(secret.id(), 1L)).isEqualTo("enc:12345");
        assertThat(repository.findValue(phone.id(), 1L)).isEqualTo("13900139000");
        assertThat(service.mapValuesByTargets("USER", List.of(1L)).get(1L))
                .containsEntry("phone", "139****9000")
                .containsEntry("secret", "1**45")
                .containsEntry("plain", "hello");
        assertThat(service.mapValuesByTargets("USER", List.of(2L)).get(2L))
                .containsEntry("phone", "138****8000")
                .containsEntry("secret", "a**de")
                .containsEntry("plain", "plain-default");

        repository.updateDefinition(phone.id(), new DictionaryDefinitionUpdate(
                "手机号", null, 20, null, null, true, null, null), 2L);
        assertThatThrownBy(() -> service.mapValuesByTargets("USER", List.of(1L)))
                .isInstanceOf(DictionaryException.class)
                .satisfies(error -> assertThat(((DictionaryException) error).getCode())
                        .isEqualTo(DictionaryErrors.MASK_FAILED.code()));

        repository.updateDefinition(phone.id(), new DictionaryDefinitionUpdate(
                "手机号", null, 20, null, null, true, new DictionaryMaskConfig("UNKNOWN", null, null), null), 3L);
        assertThatThrownBy(() -> service.mapValuesByTargets("USER", List.of(1L)))
                .isInstanceOf(DictionaryException.class)
                .satisfies(error -> assertThat(((DictionaryException) error).getCode())
                        .isEqualTo(DictionaryErrors.MASK_FAILED.code()));
    }

    @Test
    void updateEchoProtectionKeepsMaskedValuesWhileDefaultsAndClearFollowNormalRules() {
        DictionaryDefinitionView phone = definitionService.create(displayCommand(
                "USER", "phone", "TEXT", 20, false, true, new DictionaryMaskConfig("PHONE", null, null),
                "13800138000"));
        DictionaryDefinitionView level = definitionService.create(new CreateDictionaryDefinitionCommand(
                "USER", "level", "level", "NUMBER", null, "100000", null,
                false, true, new DictionaryMaskConfig("CUSTOM", 2, 0), "12345", null));

        service.replaceValues("USER", 1L, mapOf("phone", "13900139000"));
        assertThat(service.mapValuesByTargets("USER", List.of(1L)).get(1L))
                .containsEntry("phone", "139****9000")
                .containsEntry("level", "12***");

        // 修改路径：回写当前脱敏形态视为未修改，原显式值保留、默认值不产生显式记录。
        service.replaceValuesOnUpdate("USER", 1L, mapOf("phone", "139****9000", "level", "12***"));
        assertThat(repository.findValue(phone.id(), 1L)).isEqualTo("13900139000");
        assertThat(repository.findValue(level.id(), 1L)).isNull();
        assertThat(service.mapValuesByTargets("USER", List.of(1L)).get(1L))
                .containsEntry("phone", "139****9000")
                .containsEntry("level", "12***");

        // 修改路径：新明文按规则校验保存，空白清除显式值。
        service.replaceValuesOnUpdate("USER", 1L, mapOf("phone", "13700137000", "level", ""));
        assertThat(repository.findValue(phone.id(), 1L)).isEqualTo("13700137000");
        assertThat(service.mapValuesByTargets("USER", List.of(1L)).get(1L))
                .containsEntry("phone", "137****7000")
                .containsEntry("level", "12***");

        // NUMBER 的脱敏形态不触发数字格式校验失败。
        service.replaceValues("USER", 2L, mapOf("level", "67890"));
        assertThat(service.mapValuesByTargets("USER", List.of(2L)).get(2L))
                .containsEntry("level", "67***");
        service.replaceValuesOnUpdate("USER", 2L, mapOf("level", "67***"));
        assertThat(repository.findValue(level.id(), 2L)).isEqualTo("67890");
        service.replaceValuesOnUpdate("USER", 2L, mapOf("level", "67891"));
        assertThat(repository.findValue(level.id(), 2L)).isEqualTo("67891");

        // 新增路径不启用回写保护：等于默认值脱敏形态的字面值按新明文保存。
        service.replaceValues("USER", 3L, mapOf("phone", "138****8000"));
        assertThat(repository.findValue(phone.id(), 3L)).isEqualTo("138****8000");
        assertThat(repository.findValue(level.id(), 3L)).isNull();
    }

    @Test
    void customStrategyTakesPrecedenceSupportsCustomTypeAndReceivesCiphertext() {
        RecordingStrategy userStrategy = new RecordingStrategy("USER");
        RecordingStrategy teamStrategy = new RecordingStrategy("TEAM");
        InMemoryDictionaryRepository localRepository = new InMemoryDictionaryRepository();
        DefaultDictionaryValueStrategy localDefault = new DefaultDictionaryValueStrategy(localRepository);
        DefaultDictionaryValueService customService = new DefaultDictionaryValueService(
                localRepository, localDefault, List.of(teamStrategy, userStrategy, localDefault),
                cipher, typeResolver);
        DefaultDictionaryDefinitionService customDefinitions = new DefaultDictionaryDefinitionService(
                localRepository, customService, cipher, typeResolver);

        assertThat(customService.supportsType("USER")).isTrue();
        assertThat(customService.supportsType("TEAM")).isTrue();

        DictionaryDefinitionView secret = customDefinitions.create(command("USER", "secret", "TEXT", 10,
                null, null, true, "d"));
        customService.replaceValues("USER", 5L, mapOf("secret", "plain"));
        assertThat(userStrategy.stored(secret.id(), 5L)).isEqualTo("enc:plain");
        assertThat(localRepository.findValue(secret.id(), 5L)).isNull();
        assertThat(customService.mapValuesByTargets("USER", List.of(5L)).get(5L))
                .containsEntry("secret", "plain");

        DictionaryDefinitionView teamField = customDefinitions.create(command("TEAM", "team_field", "TEXT",
                10, null, null, false, "d"));
        customService.replaceValues("TEAM", 6L, mapOf("team_field", "team-value"));
        assertThat(teamStrategy.stored(teamField.id(), 6L)).isEqualTo("team-value");
        assertThat(customService.mapValuesByTargets("TEAM", List.of(6L)).get(6L))
                .containsEntry("team_field", "team-value");
        assertThat(localRepository.valuesSnapshot()).isEmpty();

        customService.deleteByTarget("TEAM", 6L);
        assertThat(teamStrategy.stored(teamField.id(), 6L)).isNull();
        assertThat(customService.mapValuesByTargets("TEAM", List.of(6L)).get(6L))
                .containsEntry("team_field", "d");
        customDefinitions.delete(teamField.id());
        assertThat(teamStrategy.deletedByDict()).contains(teamField.id());
    }

    @Test
    void orderedCustomStrategiesRespectOrder() {
        FirstUserStrategy first = new FirstUserStrategy();
        SecondUserStrategy second = new SecondUserStrategy();
        DefaultDictionaryValueService orderedService = new DefaultDictionaryValueService(
                repository, defaultStrategy, List.of(second, first, defaultStrategy), cipher, typeResolver);
        DefaultDictionaryDefinitionService orderedDefinitions =
                new DefaultDictionaryDefinitionService(repository, orderedService, cipher, typeResolver);
        DictionaryDefinitionView define = orderedDefinitions.create(command("USER", "a", "TEXT", 5,
                null, null, false, null));
        orderedService.replaceValues("USER", 1L, mapOf("a", "v"));
        assertThat(first.stored(define.id(), 1L)).isEqualTo("v");
        assertThat(second.stored(define.id(), 1L)).isNull();
    }

    @Test
    void deletesValuesByTargetAndDefinition() {
        DictionaryDefinitionView a = definitionService.create(command("USER", "a", "TEXT", 5, null,
                null, false, null));
        DictionaryDefinitionView b = definitionService.create(command("USER", "b", "TEXT", 5, null,
                null, false, null));
        service.replaceValues("USER", 1L, mapOf("a", "1a", "b", "1b"));
        service.replaceValues("USER", 2L, mapOf("a", "2a"));

        service.deleteByTarget("USER", 1L);
        assertThat(service.mapValuesByTargets("USER", List.of(1L))).isEmpty();
        assertThat(service.mapValuesByTargets("USER", List.of(2L)).get(2L))
                .containsEntry("a", "2a");

        service.deleteByDefinition(a.id());
        assertThat(service.mapValuesByTargets("USER", List.of(2L))).isEmpty();
        service.deleteByDefinition(999999L);
    }

    private static CreateDictionaryDefinitionCommand command(String type, String code, String valueType,
                                                              Integer maxLength, String maxValue,
                                                              List<DictionaryOption> options,
                                                              boolean storageEncrypted, String defaultValue) {
        return new CreateDictionaryDefinitionCommand(
                type, code, code, valueType, maxLength, maxValue, options,
                storageEncrypted, false, null, defaultValue, null);
    }

    private static CreateDictionaryDefinitionCommand displayCommand(String type, String code, String valueType,
                                                                    Integer maxLength, boolean storageEncrypted,
                                                                    boolean displayEncrypted,
                                                                    DictionaryMaskConfig maskConfig,
                                                                    String defaultValue) {
        return new CreateDictionaryDefinitionCommand(
                type, code, code, valueType, maxLength, null, null,
                storageEncrypted, displayEncrypted, maskConfig, defaultValue, null);
    }

    private static Map<String, String> mapOf(String... entries) {
        Map<String, String> result = new LinkedHashMap<>();
        for (int i = 0; i < entries.length; i += 2) {
            result.put(entries[i], entries[i + 1]);
        }
        return result;
    }

    private static class RecordingStrategy implements DictionaryValueStrategy {

        private final String supportedType;
        private final Map<Long, Map<Long, String>> values = new LinkedHashMap<>();
        private final List<Long> deletedByDict = new java.util.ArrayList<>();

        RecordingStrategy(String supportedType) {
            this.supportedType = supportedType;
        }

        @Override
        public boolean supports(String type) {
            return supportedType.equals(type);
        }

        @Override
        public Map<Long, Map<Long, String>> listValues(Collection<Long> dictIds, Collection<Long> targetIds) {
            Map<Long, Map<Long, String>> result = new LinkedHashMap<>();
            for (Long targetId : targetIds) {
                Map<Long, String> byDict = new LinkedHashMap<>();
                for (Long dictId : dictIds) {
                    String value = stored(dictId, targetId);
                    if (value != null) {
                        byDict.put(dictId, value);
                    }
                }
                if (!byDict.isEmpty()) {
                    result.put(targetId, byDict);
                }
            }
            return result;
        }

        @Override
        public String getValue(Long dictId, Long targetId) {
            return stored(dictId, targetId);
        }

        @Override
        public void save(Long dictId, Long targetId, String value) {
            values.computeIfAbsent(dictId, key -> new LinkedHashMap<>()).put(targetId, value);
        }

        @Override
        public void delete(Long dictId, Long targetId) {
            Map<Long, String> byTarget = values.get(dictId);
            if (byTarget != null) {
                byTarget.remove(targetId);
            }
        }

        @Override
        public void deleteByDict(Long dictId) {
            deletedByDict.add(dictId);
            values.remove(dictId);
        }

        @Override
        public void deleteByTarget(Long targetId) {
            values.values().forEach(byTarget -> byTarget.remove(targetId));
        }

        String stored(Long dictId, Long targetId) {
            Map<Long, String> byTarget = values.get(dictId);
            return byTarget == null ? null : byTarget.get(targetId);
        }

        List<Long> deletedByDict() {
            return deletedByDict;
        }
    }

    @Order(1)
    private static final class FirstUserStrategy extends RecordingStrategy {
        private FirstUserStrategy() {
            super("USER");
        }
    }

    @Order(2)
    private static final class SecondUserStrategy extends RecordingStrategy {
        private SecondUserStrategy() {
            super("USER");
        }
    }
}
