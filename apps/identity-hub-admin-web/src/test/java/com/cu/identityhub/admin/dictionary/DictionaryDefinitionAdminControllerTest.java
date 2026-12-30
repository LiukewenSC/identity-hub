package com.cu.identityhub.admin.dictionary;

import com.cu.identityhub.admin.dictionary.dto.CreateDictionaryDefinitionReq;
import com.cu.identityhub.admin.dictionary.dto.DictionaryDefinitionDetailResp;
import com.cu.identityhub.admin.dictionary.dto.DictionaryDefinitionItemResp;
import com.cu.identityhub.admin.dictionary.dto.UpdateDictionaryDefinitionReq;
import com.cu.identityhub.admin.security.AdminFunction;
import com.cu.identityhub.host.audit.Audited;
import com.cu.identityhub.host.dictionary.CreateDictionaryDefinitionCommand;
import com.cu.identityhub.host.dictionary.DictionaryErrors;
import com.cu.identityhub.host.dictionary.DictionaryException;
import com.cu.identityhub.host.dictionary.DictionaryMaskConfig;
import com.cu.identityhub.host.dictionary.DictionaryOption;
import com.cu.identityhub.host.dictionary.UpdateDictionaryDefinitionCommand;
import com.cu.identityhub.kernel.web.error.GlobalExceptionHandler;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.lang.reflect.Method;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 验证数据字典定义管理接口的路由、请求响应字段、展示加密配置映射、错误映射、功能标注与审计标注。
 *
 * @author kewen
 * @since 2026-12-30
 */
class DictionaryDefinitionAdminControllerTest {

    private DictionaryDefinitionAdminService adminService;
    private MockMvc mvc;

    @BeforeEach
    void setUp() {
        adminService = mock(DictionaryDefinitionAdminService.class);
        mvc = MockMvcBuilders.standaloneSetup(new DictionaryDefinitionAdminController(adminService))
                .setControllerAdvice(new GlobalExceptionHandler())
                .build();
    }

    @Test
    void listsAndPagesDefinitions() throws Exception {
        DictionaryDefinitionItemResp item = new DictionaryDefinitionItemResp(
                123L, "USER", "employee_no", "工号", "TEXT", 8, null, null,
                true, true, new DictionaryMaskConfig("PHONE", null, null),
                "A001", "备注", 1000L, 2000L);
        when(adminService.list("USER")).thenReturn(List.of(item));
        when(adminService.page("USER", 2, 10)).thenReturn(
                new com.cu.identityhub.admin.dictionary.dto.DictionaryDefinitionPageResp(
                        List.of(item), 11, 2, 10));

        mvc.perform(get("/api/admin/v1/dictionary-definitions").param("type", "USER"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data[0].code").value("employee_no"))
                .andExpect(jsonPath("$.data[0].defaultValue").value("A001"))
                .andExpect(jsonPath("$.data[0].storageEncrypted").value(true))
                .andExpect(jsonPath("$.data[0].displayEncrypted").value(true))
                .andExpect(jsonPath("$.data[0].maskConfig.type").value("PHONE"))
                .andExpect(jsonPath("$.data[0].encrypted").doesNotExist())
                .andExpect(jsonPath("$.data[0].createdAt").value(1000));

        mvc.perform(get("/api/admin/v1/dictionary-definitions/page")
                        .param("type", "USER").param("page", "2").param("size", "10"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total").value(11))
                .andExpect(jsonPath("$.data.page").value(2))
                .andExpect(jsonPath("$.data.items[0].name").value("工号"));
    }

    @Test
    void createsAndUpdatesDefinition() throws Exception {
        when(adminService.create(any())).thenReturn(detail());
        when(adminService.update(eq(5L), any())).thenReturn(new DictionaryDefinitionDetailResp(
                5L, "USER", "employee_no", "新工号", "TEXT", 8, null, null,
                true, true, new DictionaryMaskConfig("CUSTOM", 1, 2), null, null, 1L, 3L));

        mvc.perform(post("/api/admin/v1/dictionary-definitions")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"type":"USER","code":"employee_no","name":"工号",
                                 "valueType":"TEXT","maxLength":8,"storageEncrypted":true,
                                 "displayEncrypted":true,"maskConfig":{"type":"PHONE"},
                                 "defaultValue":"A001","remark":"备注"}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.code").value("employee_no"))
                .andExpect(jsonPath("$.data.defaultValue").value("A001"))
                .andExpect(jsonPath("$.data.storageEncrypted").value(true))
                .andExpect(jsonPath("$.data.displayEncrypted").value(true))
                .andExpect(jsonPath("$.data.maskConfig.type").value("PHONE"));

        mvc.perform(put("/api/admin/v1/dictionary-definitions/5")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"name":"新工号","remark":"","displayEncrypted":true,
                                 "maskConfig":{"type":"CUSTOM","prefix":1,"suffix":2},"defaultValue":""}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.name").value("新工号"))
                .andExpect(jsonPath("$.data.maskConfig.type").value("CUSTOM"))
                .andExpect(jsonPath("$.data.maskConfig.prefix").value(1))
                .andExpect(jsonPath("$.data.maskConfig.suffix").value(2));

        ArgumentCaptor<CreateDictionaryDefinitionReq> create = ArgumentCaptor.forClass(
                CreateDictionaryDefinitionReq.class);
        verify(adminService).create(create.capture());
        assertThat(create.getValue().type()).isEqualTo("USER");
        assertThat(create.getValue().maxLength()).isEqualTo(8);
        assertThat(create.getValue().storageEncrypted()).isTrue();
        assertThat(create.getValue().displayEncrypted()).isTrue();
        assertThat(create.getValue().maskConfig()).isEqualTo(new DictionaryMaskConfig("PHONE", null, null));
        ArgumentCaptor<UpdateDictionaryDefinitionReq> update = ArgumentCaptor.forClass(
                UpdateDictionaryDefinitionReq.class);
        verify(adminService).update(eq(5L), update.capture());
        assertThat(update.getValue().remark()).isEmpty();
        assertThat(update.getValue().defaultValue()).isEmpty();
        assertThat(update.getValue().displayEncrypted()).isTrue();
        assertThat(update.getValue().maskConfig()).isEqualTo(new DictionaryMaskConfig("CUSTOM", 1, 2));
    }

    @Test
    void deletesDefinitionAndMapsBusinessErrors() throws Exception {
        when(adminService.create(any())).thenThrow(new DictionaryException(
                DictionaryErrors.INVALID_FIELD, "code", "code: INVALID_CODE"));
        when(adminService.update(eq(6L), any())).thenThrow(new DictionaryException(
                DictionaryErrors.DISPLAY_CONFIG_INVALID, "maskConfig", "maskConfig: INVALID"));

        mvc.perform(delete("/api/admin/v1/dictionary-definitions/9"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true));
        verify(adminService).delete(9L);

        mvc.perform(post("/api/admin/v1/dictionary-definitions")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("DICTIONARY_FIELD_INVALID"));

        mvc.perform(put("/api/admin/v1/dictionary-definitions/6")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"displayEncrypted\":true,\"maskConfig\":{\"type\":\"UNKNOWN\"}}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("DICTIONARY_DISPLAY_CONFIG_INVALID"));
    }

    @Test
    void endpointsDeclareFunctionOperationsAndWriteAudit() throws Exception {
        assertOperation("list", new Class[]{String.class}, "read", false);
        assertOperation("page", new Class[]{String.class, Integer.class, Integer.class}, "read", false);
        assertOperation("create", new Class[]{CreateDictionaryDefinitionReq.class}, "create", true);
        assertOperation("update", new Class[]{long.class, UpdateDictionaryDefinitionReq.class}, "update", true);
        assertOperation("delete", new Class[]{long.class}, "delete", true);
    }

    @Test
    void serviceMapsCommandsAndViewsThroughDomainService() {
        com.cu.identityhub.host.dictionary.DictionaryDefinitionService definitions =
                mock(com.cu.identityhub.host.dictionary.DictionaryDefinitionService.class);
        DictionaryDefinitionAdminService service = new DictionaryDefinitionAdminService(definitions);
        com.cu.identityhub.host.dictionary.DictionaryDefinitionView view =
                new com.cu.identityhub.host.dictionary.DictionaryDefinitionView(
                        5L, "USER", "employee_no", "工号", "LIST", null, null,
                        List.of(new DictionaryOption("A", "甲")),
                        false, true, new DictionaryMaskConfig("PHONE", null, null),
                        "A", "备注", 1L, 2L);
        when(definitions.list("USER")).thenReturn(List.of(view));
        when(definitions.page(any())).thenReturn(
                new com.cu.identityhub.host.dictionary.DictionaryDefinitionPage(List.of(view), 1, 1, 20));
        when(definitions.create(any())).thenReturn(view);
        when(definitions.update(eq(5L), any())).thenReturn(view);

        assertThat(service.list("USER").get(0).options().get(0).label()).isEqualTo("甲");
        assertThat(service.list("USER").get(0).storageEncrypted()).isFalse();
        assertThat(service.list("USER").get(0).displayEncrypted()).isTrue();
        assertThat(service.list("USER").get(0).maskConfig())
                .isEqualTo(new DictionaryMaskConfig("PHONE", null, null));
        assertThat(service.page("USER", null, null).items()).hasSize(1);
        assertThat(service.create(new CreateDictionaryDefinitionReq(
                "USER", "employee_no", "工号", "LIST", null, null,
                List.of(new DictionaryOption("A", "甲")),
                true, true, new DictionaryMaskConfig("CUSTOM", 1, 1), "A", "备注")).defaultValue())
                .isEqualTo("A");
        assertThat(service.update(5L, new UpdateDictionaryDefinitionReq(
                "新名称", "", null, null, null, true, new DictionaryMaskConfig("EMAIL", null, null), ""))
                .name()).isEqualTo("工号");
        service.delete(5L);
        verify(definitions).delete(5L);

        ArgumentCaptor<CreateDictionaryDefinitionCommand> create =
                ArgumentCaptor.forClass(CreateDictionaryDefinitionCommand.class);
        verify(definitions).create(create.capture());
        assertThat(create.getValue().storageEncrypted()).isTrue();
        assertThat(create.getValue().displayEncrypted()).isTrue();
        assertThat(create.getValue().maskConfig()).isEqualTo(new DictionaryMaskConfig("CUSTOM", 1, 1));
        ArgumentCaptor<UpdateDictionaryDefinitionCommand> update =
                ArgumentCaptor.forClass(UpdateDictionaryDefinitionCommand.class);
        verify(definitions).update(eq(5L), update.capture());
        assertThat(update.getValue().displayEncrypted()).isTrue();
        assertThat(update.getValue().maskConfig()).isEqualTo(new DictionaryMaskConfig("EMAIL", null, null));
    }

    private void assertOperation(String name, Class<?>[] parameterTypes, String operation, boolean audited)
            throws Exception {
        Method method = DictionaryDefinitionAdminController.class.getMethod(name, parameterTypes);
        AdminFunction function = method.getAnnotation(AdminFunction.class);
        assertThat(function).isNotNull();
        assertThat(function.function()).isEqualTo("data-dictionary");
        assertThat(function.operation()).isEqualTo(operation);
        Audited audit = method.getAnnotation(Audited.class);
        if (audited) {
            assertThat(audit).isNotNull();
            assertThat(audit.action()).startsWith("admin.dictionary_definition.");
            assertThat(audit.targetType()).isEqualTo("DICT_DEFINITION");
        } else {
            assertThat(audit).isNull();
        }
    }

    private static DictionaryDefinitionDetailResp detail() {
        return new DictionaryDefinitionDetailResp(
                5L, "USER", "employee_no", "工号", "TEXT", 8, null, null,
                true, true, new DictionaryMaskConfig("PHONE", null, null),
                "A001", "备注", 1L, 2L);
    }
}
