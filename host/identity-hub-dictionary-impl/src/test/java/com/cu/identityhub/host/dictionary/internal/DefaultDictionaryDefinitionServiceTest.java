package com.cu.identityhub.host.dictionary.internal;

import com.cu.identityhub.host.dictionary.CreateDictionaryDefinitionCommand;
import com.cu.identityhub.host.dictionary.DictionaryDefinitionPage;
import com.cu.identityhub.host.dictionary.DictionaryDefinitionQuery;
import com.cu.identityhub.host.dictionary.DictionaryDefinitionView;
import com.cu.identityhub.host.dictionary.DictionaryErrors;
import com.cu.identityhub.host.dictionary.DictionaryException;
import com.cu.identityhub.host.dictionary.DictionaryMaskConfig;
import com.cu.identityhub.host.dictionary.DictionaryOption;
import com.cu.identityhub.host.dictionary.DictionaryValueService;
import com.cu.identityhub.host.dictionary.UpdateDictionaryDefinitionCommand;
import com.cu.identityhub.host.dictionary.internal.repository.DictionaryRepository;
import com.cu.identityhub.host.dictionary.internal.strategy.DictionaryTypeResolver;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 验证数据字典定义服务的定义配置、展示加密规则、默认值加解密、更新语义、分页与删除级联。
 *
 * @author kewen
 * @since 2026-12-30
 */
class DefaultDictionaryDefinitionServiceTest {

    private InMemoryDictionaryRepository repository;
    private FakeTextCipher cipher;
    private DefaultDictionaryValueService valueService;
    private DefaultDictionaryDefinitionService service;

    @BeforeEach
    void setUp() {
        repository = new InMemoryDictionaryRepository();
        cipher = new FakeTextCipher();
        DictionaryTypeResolver typeResolver = TestDictionaryStrategies.typeResolver();
        DefaultDictionaryValueStrategy strategy = new DefaultDictionaryValueStrategy(repository);
        valueService = new DefaultDictionaryValueService(
                repository, strategy, List.of(strategy), cipher, typeResolver);
        service = new DefaultDictionaryDefinitionService(repository, valueService, cipher, typeResolver);
    }

    @Test
    void createsFourValueTypesWithNormalizedConfigurationAndPlainDefault() {
        DictionaryDefinitionView text = service.create(textCommand("USER", "employee_no", "工号",
                8, true, " A001 ", " 备注 "));
        assertThat(text.id()).isPositive();
        assertThat(text.defaultValue()).isEqualTo(" A001 ");
        assertThat(text.remark()).isEqualTo("备注");
        assertThat(text.options()).isNull();
        assertThat(text.storageEncrypted()).isTrue();
        assertThat(text.displayEncrypted()).isFalse();
        assertThat(text.maskConfig()).isNull();
        assertThat(repository.findDefinition(text.id()).orElseThrow().defaultValue())
                .isEqualTo("enc: A001 ");

        DictionaryDefinitionView number = service.create(new CreateDictionaryDefinitionCommand(
                "USER", "level", "职级", "NUMBER", null, "0010.50", null,
                false, false, null, "010.0", null));
        assertThat(number.maxValue()).isEqualTo("10.5");
        assertThat(number.defaultValue()).isEqualTo("10");

        DictionaryDefinitionView list = service.create(new CreateDictionaryDefinitionCommand(
                "DEPT", "category", "分类", "LIST", null, null,
                List.of(new DictionaryOption(" HIGH ", " 高级 "), new DictionaryOption("LOW", "低级")),
                false, false, null, "HIGH", null));
        assertThat(list.options()).containsExactly(
                new DictionaryOption("HIGH", "高级"), new DictionaryOption("LOW", "低级"));
        assertThat(list.maxLength()).isNull();

        DictionaryDefinitionView bool = service.create(new CreateDictionaryDefinitionCommand(
                "ROLE", "sensitive", "敏感角色", "BOOLEAN", null, null, null,
                false, false, null, "false", null));
        assertThat(bool.valueType()).isEqualTo("BOOLEAN");
        assertThat(bool.storageEncrypted()).isFalse();
        assertThat(bool.defaultValue()).isEqualTo("false");

        assertThat(service.list("USER")).extracting(DictionaryDefinitionView::code)
                .containsExactly("employee_no", "level");
        assertThat(service.list(null)).hasSize(4);
    }

    @Test
    void createsDisplayEncryptedDefinitionWithoutChangingStorageEncryptionSemantics() {
        DictionaryDefinitionView both = service.create(new CreateDictionaryDefinitionCommand(
                "USER", "phone", "手机号", "TEXT", 20, null, null,
                true, true, new DictionaryMaskConfig(" phone ", null, null), "13800138000", null));
        assertThat(both.storageEncrypted()).isTrue();
        assertThat(both.displayEncrypted()).isTrue();
        assertThat(both.maskConfig()).isEqualTo(new DictionaryMaskConfig("PHONE", null, null));
        assertThat(both.defaultValue()).isEqualTo("13800138000");
        assertThat(repository.findDefinition(both.id()).orElseThrow().defaultValue())
                .isEqualTo("enc:13800138000");
        assertThat(repository.findDefinition(both.id()).orElseThrow().maskConfig())
                .isEqualTo(new DictionaryMaskConfig("PHONE", null, null));

        DictionaryDefinitionView displayOnly = service.create(new CreateDictionaryDefinitionCommand(
                "USER", "email", "邮箱", "TEXT", 40, null, null,
                false, true, new DictionaryMaskConfig("email", null, null), "alice@example.com", null));
        assertThat(displayOnly.storageEncrypted()).isFalse();
        assertThat(displayOnly.displayEncrypted()).isTrue();
        assertThat(displayOnly.maskConfig()).isEqualTo(new DictionaryMaskConfig("EMAIL", null, null));
        assertThat(repository.findDefinition(displayOnly.id()).orElseThrow().defaultValue())
                .isEqualTo("alice@example.com");

        DictionaryDefinitionView custom = service.create(new CreateDictionaryDefinitionCommand(
                "USER", "secret_no", "密号", "NUMBER", null, "100000", null,
                true, true, new DictionaryMaskConfig("custom", 1, 2), "12345", null));
        assertThat(custom.maskConfig()).isEqualTo(new DictionaryMaskConfig("CUSTOM", 1, 2));
        assertThat(service.list("USER")).filteredOn(item -> item.id() == custom.id()).singleElement()
                .extracting(DictionaryDefinitionView::maskConfig)
                .isEqualTo(new DictionaryMaskConfig("CUSTOM", 1, 2));
    }

    @Test
    void rejectsInvalidDisplayConfigurationByTypeAndRule() {
        assertDisplayInvalid(() -> service.create(new CreateDictionaryDefinitionCommand(
                "DEPT", "code", "名称", "TEXT", 8, null, null,
                false, true, new DictionaryMaskConfig("PHONE", null, null), null, null)), "displayEncrypted");
        assertDisplayInvalid(() -> service.create(new CreateDictionaryDefinitionCommand(
                "ROLE", "code", "名称", "TEXT", 8, null, null,
                false, true, new DictionaryMaskConfig("PHONE", null, null), null, null)), "displayEncrypted");
        assertDisplayInvalid(() -> service.create(new CreateDictionaryDefinitionCommand(
                "USER", "code", "名称", "LIST", null, null, List.of(new DictionaryOption("A", "A")),
                false, true, new DictionaryMaskConfig("PHONE", null, null), null, null)), "displayEncrypted");
        assertDisplayInvalid(() -> service.create(new CreateDictionaryDefinitionCommand(
                "USER", "code", "名称", "BOOLEAN", null, null, null,
                false, true, new DictionaryMaskConfig("PHONE", null, null), null, null)), "displayEncrypted");
        assertDisplayInvalid(() -> service.create(new CreateDictionaryDefinitionCommand(
                "USER", "code", "名称", "TEXT", 8, null, null,
                false, true, null, null, null)), "maskConfig");
        assertDisplayInvalid(() -> service.create(new CreateDictionaryDefinitionCommand(
                "USER", "code", "名称", "TEXT", 8, null, null,
                false, true, new DictionaryMaskConfig("UNKNOWN", null, null), null, null)), "maskConfig");
        assertDisplayInvalid(() -> service.create(new CreateDictionaryDefinitionCommand(
                "USER", "code", "名称", "TEXT", 8, null, null,
                false, true, new DictionaryMaskConfig("PHONE", 1, null), null, null)), "maskConfig");
        assertDisplayInvalid(() -> service.create(new CreateDictionaryDefinitionCommand(
                "USER", "code", "名称", "TEXT", 8, null, null,
                false, true, new DictionaryMaskConfig("CUSTOM", 0, 0), null, null)), "maskConfig");
        assertDisplayInvalid(() -> service.create(new CreateDictionaryDefinitionCommand(
                "USER", "code", "名称", "TEXT", 8, null, null,
                false, true, new DictionaryMaskConfig("CUSTOM", null, 1), null, null)), "maskConfig");
        assertThat(repository.countDefinitions(null)).isZero();
    }

    @Test
    void rejectsDuplicateCodeWithinSameTypeOnly() {
        service.create(textCommand("USER", "employee_no", "工号", 8, false, null, null));
        assertThatThrownBy(() -> service.create(
                textCommand("USER", " employee_no ", "重复", 8, false, null, null)))
                .isInstanceOf(DictionaryException.class)
                .satisfies(error -> assertThat(((DictionaryException) error).getCode())
                        .isEqualTo(DictionaryErrors.DEFINITION_ALREADY_EXISTS.code()));

        assertThat(service.create(textCommand("DEPT", "employee_no", "部门工号", 8, false, null, null))
                .type()).isEqualTo("DEPT");
    }

    @Test
    void validatesTypeFieldsAndDefaultValue() {
        assertThatThrownBy(() -> service.create(textCommand("UNKNOWN", "code", "名称", 8,
                false, null, null)))
                .isInstanceOf(DictionaryException.class)
                .satisfies(error -> {
                    DictionaryException exception = (DictionaryException) error;
                    assertThat(exception.getCode()).isEqualTo(DictionaryErrors.TYPE_UNSUPPORTED.code());
                    assertThat(exception.getField()).isEqualTo("type");
                });
        assertCode(() -> service.create(textCommand("USER", "bad:code", "名称", 8,
                false, null, null)), DictionaryErrors.INVALID_FIELD);
        assertFieldInvalid(() -> service.create(textCommand("USER", "code", " ", 8,
                false, null, null)), "name");
        assertFieldInvalid(() -> service.create(textCommand("USER", "code", "名称", null,
                false, null, null)), "maxLength");
        assertFieldInvalid(() -> service.create(new CreateDictionaryDefinitionCommand(
                "USER", "code", "名称", "NUMBER", null, "abc", null, false, false, null, null, null)),
                "maxValue");
        assertFieldInvalid(() -> service.create(new CreateDictionaryDefinitionCommand(
                "USER", "code", "名称", "LIST", null, null, List.of(),
                false, false, null, null, null)), "options");
        assertFieldInvalid(() -> service.create(new CreateDictionaryDefinitionCommand(
                "USER", "code", "名称", "BOOLEAN", null, null, null,
                false, false, null, "1", null)), "defaultValue");
        assertFieldInvalid(() -> service.create(new CreateDictionaryDefinitionCommand(
                "USER", "code", "名称", "TEXT", 2, null, null,
                false, false, null, "abc", null)), "defaultValue");
        assertFieldInvalid(() -> service.create(new CreateDictionaryDefinitionCommand(
                "USER", "code", "名称", "LIST", null, null,
                List.of(new DictionaryOption("A", "A")), false, false, null, "B", null)), "defaultValue");
        assertThat(repository.countDefinitions(null)).isZero();
    }

    @Test
    void updatesEditableFieldsWithNullPreserveAndEmptyClear() {
        DictionaryDefinitionView created = service.create(textCommand("USER", "employee_no", "工号",
                8, true, "abc", "备注"));
        DictionaryDefinitionView unchanged = service.update(created.id(),
                new UpdateDictionaryDefinitionCommand(null, null, null, null, null, null, null, null));
        assertThat(unchanged.name()).isEqualTo("工号");
        assertThat(unchanged.remark()).isEqualTo("备注");
        assertThat(unchanged.defaultValue()).isEqualTo("abc");
        assertThat(unchanged.type()).isEqualTo("USER");
        assertThat(unchanged.code()).isEqualTo("employee_no");
        assertThat(unchanged.valueType()).isEqualTo("TEXT");
        assertThat(unchanged.storageEncrypted()).isTrue();
        assertThat(unchanged.displayEncrypted()).isFalse();
        assertThat(unchanged.maskConfig()).isNull();

        DictionaryDefinitionView cleared = service.update(created.id(),
                new UpdateDictionaryDefinitionCommand(" 新名称 ", "", null, null, null, null, null, ""));
        assertThat(cleared.name()).isEqualTo("新名称");
        assertThat(cleared.remark()).isNull();
        assertThat(cleared.defaultValue()).isNull();
        assertThat(repository.findDefinition(created.id()).orElseThrow().defaultValue()).isNull();
        assertThat(cleared.storageEncrypted()).isTrue();

        assertThatThrownBy(() -> service.update(created.id(),
                new UpdateDictionaryDefinitionCommand("  ", null, null, null, null, null, null, null)))
                .isInstanceOf(DictionaryException.class);
        assertThatThrownBy(() -> service.update(created.id(),
                new UpdateDictionaryDefinitionCommand(null, null, 2, null, null, null, null, "abc")))
                .isInstanceOf(DictionaryException.class)
                .satisfies(error -> assertThat(((DictionaryException) error).getCode())
                        .isEqualTo(DictionaryErrors.INVALID_FIELD.code()));
        assertThat(repository.findDefinition(created.id()).orElseThrow().maxLength()).isEqualTo(8);
    }

    @Test
    void updateDisplayConfigSupportsKeepSwitchAndDisableNormalization() {
        DictionaryDefinitionView created = service.create(new CreateDictionaryDefinitionCommand(
                "USER", "phone", "手机号", "TEXT", 20, null, null,
                true, true, new DictionaryMaskConfig("PHONE", null, null), "13800138000", null));

        DictionaryDefinitionView kept = service.update(created.id(),
                new UpdateDictionaryDefinitionCommand(null, null, null, null, null, null, null, null));
        assertThat(kept.displayEncrypted()).isTrue();
        assertThat(kept.maskConfig()).isEqualTo(new DictionaryMaskConfig("PHONE", null, null));
        assertThat(kept.storageEncrypted()).isTrue();

        DictionaryDefinitionView changedRule = service.update(created.id(),
                new UpdateDictionaryDefinitionCommand(null, null, null, null, null, true,
                        new DictionaryMaskConfig("custom", 2, 3), null));
        assertThat(changedRule.displayEncrypted()).isTrue();
        assertThat(changedRule.maskConfig()).isEqualTo(new DictionaryMaskConfig("CUSTOM", 2, 3));
        assertThat(changedRule.storageEncrypted()).isTrue();

        DictionaryDefinitionView disabled = service.update(created.id(),
                new UpdateDictionaryDefinitionCommand(null, null, null, null, null, false, null, null));
        assertThat(disabled.displayEncrypted()).isFalse();
        assertThat(disabled.maskConfig()).isNull();
        assertThat(repository.findDefinition(created.id()).orElseThrow().maskConfig()).isNull();

        assertDisplayInvalid(() -> service.update(created.id(),
                new UpdateDictionaryDefinitionCommand(null, null, null, null, null, true, null, null)),
                "maskConfig");
        assertDisplayInvalid(() -> service.update(created.id(),
                new UpdateDictionaryDefinitionCommand(null, null, null, null, null, true,
                        new DictionaryMaskConfig("UNKNOWN", null, null), null)), "maskConfig");
    }

    @Test
    void definitionUpdatesDoNotRewriteExistingValues() {
        DictionaryDefinitionView text = service.create(textCommand("USER", "remark_field", "文本",
                5, false, null, null));
        valueService.replaceValues("USER", 11L, Map.of("remark_field", "abcde"));
        DictionaryDefinitionView tightened = service.update(text.id(),
                new UpdateDictionaryDefinitionCommand(null, null, 2, null, null, null, null, null));
        assertThat(tightened.maxLength()).isEqualTo(2);
        assertThat(valueService.mapValuesByTargets("USER", List.of(11L)).get(11L))
                .containsEntry("remark_field", "abcde");
        assertThatThrownBy(() -> valueService.replaceValues("USER", 11L, Map.of("remark_field", "abc")))
                .isInstanceOf(DictionaryException.class);

        DictionaryDefinitionView list = service.create(new CreateDictionaryDefinitionCommand(
                "DEPT", "level", "级别", "LIST", null, null,
                List.of(new DictionaryOption("HIGH", "高级"), new DictionaryOption("LOW", "低级")),
                false, false, null, null, null));
        valueService.replaceValues("DEPT", 22L, Map.of("level", "LOW"));
        service.update(list.id(), new UpdateDictionaryDefinitionCommand(
                null, null, null, null, List.of(new DictionaryOption("HIGH", "高级")), null, null, null));
        assertThat(valueService.mapValuesByTargets("DEPT", List.of(22L)).get(22L))
                .containsEntry("level", "LOW");
        assertThatThrownBy(() -> valueService.replaceValues("DEPT", 22L, Map.of("level", "LOW")))
                .isInstanceOf(DictionaryException.class);

        DictionaryDefinitionView sensitive = service.create(new CreateDictionaryDefinitionCommand(
                "USER", "phone", "手机号", "TEXT", 20, null, null,
                false, false, null, "13800138000", null));
        valueService.replaceValues("USER", 33L, Map.of("phone", "13900139000"));
        service.update(sensitive.id(), new UpdateDictionaryDefinitionCommand(
                null, null, null, null, null, true, new DictionaryMaskConfig("PHONE", null, null), null));
        assertThat(valueService.mapValuesByTargets("USER", List.of(33L)).get(33L))
                .containsEntry("phone", "139****9000");
        service.update(sensitive.id(), new UpdateDictionaryDefinitionCommand(
                null, null, null, null, null, false, null, null));
        assertThat(valueService.mapValuesByTargets("USER", List.of(33L)).get(33L))
                .containsEntry("phone", "13900139000");
    }

    @Test
    void deleteCascadesDefinitionValues() {
        DictionaryDefinitionView created = service.create(textCommand("USER", "employee_no", "工号",
                8, false, null, null));
        valueService.replaceValues("USER", 7L, Map.of("employee_no", "A001"));
        assertThat(valueService.mapValuesByTargets("USER", List.of(7L))).containsKey(7L);

        service.delete(created.id());
        assertThat(repository.findDefinition(created.id())).isEmpty();
        assertThat(valueService.mapValuesByTargets("USER", List.of(7L))).isEmpty();
        assertThatThrownBy(() -> service.delete(created.id()))
                .isInstanceOf(DictionaryException.class)
                .satisfies(error -> assertThat(((DictionaryException) error).getCode())
                        .isEqualTo(DictionaryErrors.DEFINITION_NOT_FOUND.code()));
    }

    @Test
    void deleteStopsBeforeDefinitionWhenValueCleanupFails() {
        DictionaryRepository mockRepository = mock(DictionaryRepository.class);
        DictionaryValueService mockValues = mock(DictionaryValueService.class);
        DictionaryDefinitionView view = new DictionaryDefinitionView(
                5L, "USER", "code", "名称", "TEXT", 8, null, null, false,
                false, null, null, null, 1, 1);
        when(mockRepository.findDefinition(5L)).thenReturn(java.util.Optional.of(view));
        doThrow(new DictionaryException(DictionaryErrors.VALUE_INVALID, "dicts", "cleanup failed"))
                .when(mockValues).deleteByDefinition(5L);
        DefaultDictionaryDefinitionService failing = new DefaultDictionaryDefinitionService(
                mockRepository, mockValues, cipher, TestDictionaryStrategies.typeResolver());

        assertThatThrownBy(() -> failing.delete(5L)).isInstanceOf(DictionaryException.class);
        verify(mockRepository, never()).deleteDefinition(anyLong());
    }

    @Test
    void pagesDefinitionsWithTypeFilterAndNormalizedBounds() {
        service.create(textCommand("USER", "u1", "U1", 8, false, null, null));
        service.create(textCommand("DEPT", "d1", "D1", 8, false, null, null));
        service.create(textCommand("DEPT", "d2", "D2", 8, false, null, null));

        DictionaryDefinitionPage page = service.page(new DictionaryDefinitionQuery("DEPT", null, null));
        assertThat(page.total()).isEqualTo(2);
        assertThat(page.page()).isEqualTo(1);
        assertThat(page.size()).isEqualTo(20);
        assertThat(page.items()).extracting(DictionaryDefinitionView::code).containsExactly("d1", "d2");

        DictionaryDefinitionPage second = service.page(new DictionaryDefinitionQuery("DEPT", 2, 1));
        assertThat(second.items()).extracting(DictionaryDefinitionView::code).containsExactly("d2");

        assertThat(service.page(new DictionaryDefinitionQuery(null, 0, 500)).size()).isEqualTo(200);
        assertThat(service.page(new DictionaryDefinitionQuery("ROLE", 1, 10)).total()).isZero();
    }

    private static CreateDictionaryDefinitionCommand textCommand(String type, String code, String name,
                                                                 Integer maxLength, boolean storageEncrypted,
                                                                 String defaultValue, String remark) {
        return new CreateDictionaryDefinitionCommand(
                type, code, name, "TEXT", maxLength, null, null,
                storageEncrypted, false, null, defaultValue, remark);
    }

    private static void assertFieldInvalid(org.assertj.core.api.ThrowableAssert.ThrowingCallable call,
                                           String field) {
        assertThatThrownBy(call)
                .isInstanceOf(DictionaryException.class)
                .satisfies(error -> {
                    DictionaryException exception = (DictionaryException) error;
                    assertThat(exception.getCode()).isEqualTo(DictionaryErrors.INVALID_FIELD.code());
                    assertThat(exception.getField()).isEqualTo(field);
                });
    }

    private static void assertDisplayInvalid(org.assertj.core.api.ThrowableAssert.ThrowingCallable call,
                                             String field) {
        assertThatThrownBy(call)
                .isInstanceOf(DictionaryException.class)
                .satisfies(error -> {
                    DictionaryException exception = (DictionaryException) error;
                    assertThat(exception.getCode()).isEqualTo(DictionaryErrors.DISPLAY_CONFIG_INVALID.code());
                    assertThat(exception.getField()).isEqualTo(field);
                });
    }

    private static void assertCode(org.assertj.core.api.ThrowableAssert.ThrowingCallable call,
                                   com.cu.identityhub.core.exception.ErrorDefinition definition) {
        assertThatThrownBy(call)
                .isInstanceOf(DictionaryException.class)
                .satisfies(error -> assertThat(((DictionaryException) error).getCode())
                        .isEqualTo(definition.code()));
    }
}
