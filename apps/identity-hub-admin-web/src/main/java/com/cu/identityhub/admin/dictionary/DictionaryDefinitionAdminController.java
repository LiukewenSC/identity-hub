package com.cu.identityhub.admin.dictionary;

import com.cu.identityhub.admin.dictionary.dto.CreateDictionaryDefinitionReq;
import com.cu.identityhub.admin.dictionary.dto.DictionaryDefinitionDetailResp;
import com.cu.identityhub.admin.dictionary.dto.DictionaryDefinitionItemResp;
import com.cu.identityhub.admin.dictionary.dto.DictionaryDefinitionPageResp;
import com.cu.identityhub.admin.dictionary.dto.UpdateDictionaryDefinitionReq;
import com.cu.identityhub.admin.security.AdminFunction;
import com.cu.identityhub.core.web.ApiResult;
import com.cu.identityhub.host.audit.Audited;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * 数据字典定义管理接口：只管理全局字典定义，不暴露对象字典值的独立 CRUD。
 *
 * <p>所有请求由管理端会话过滤器保护，并按内置功能 data-dictionary 的操作判定授权。</p>
 *
 * @author kewen
 * @since 2026-12-30
 */
@RestController
@RequestMapping("/api/admin/v1/dictionary-definitions")
public class DictionaryDefinitionAdminController {

    /** 管理端字典定义服务。 */
    private final DictionaryDefinitionAdminService adminService;

    /**
     * 创建控制器。
     *
     * @param adminService 管理端字典定义服务
     */
    public DictionaryDefinitionAdminController(DictionaryDefinitionAdminService adminService) {
        this.adminService = adminService;
    }

    /**
     * 查询字典定义列表，可按类型过滤。
     *
     * @param type 目标类型，可选
     * @return 定义列表
     */
    @GetMapping
    @AdminFunction(function = "data-dictionary", operation = "read")
    public ApiResult<List<DictionaryDefinitionItemResp>> list(@RequestParam(required = false) String type) {
        return ApiResult.ok(adminService.list(type));
    }

    /**
     * 分页查询字典定义，可按类型过滤。
     *
     * @param type 目标类型，可选
     * @param page 页码
     * @param size 每页大小
     * @return 定义分页结果
     */
    @GetMapping("/page")
    @AdminFunction(function = "data-dictionary", operation = "read")
    public ApiResult<DictionaryDefinitionPageResp> page(@RequestParam(required = false) String type,
                                                         @RequestParam(required = false) Integer page,
                                                         @RequestParam(required = false) Integer size) {
        return ApiResult.ok(adminService.page(type, page, size));
    }

    /**
     * 新增字典定义。
     *
     * @param request 新增请求
     * @return 新建定义
     */
    @PostMapping
    @Audited(action = "admin.dictionary_definition.created", targetType = "DICT_DEFINITION")
    @AdminFunction(function = "data-dictionary", operation = "create")
    public ApiResult<DictionaryDefinitionDetailResp> create(@RequestBody CreateDictionaryDefinitionReq request) {
        return ApiResult.ok(adminService.create(request));
    }

    /**
     * 修改字典定义可编辑字段。
     *
     * @param id      定义主键
     * @param request 修改请求
     * @return 修改后的定义
     */
    @PutMapping("/{id}")
    @Audited(action = "admin.dictionary_definition.updated", targetType = "DICT_DEFINITION", targetIdParam = "id")
    @AdminFunction(function = "data-dictionary", operation = "update")
    public ApiResult<DictionaryDefinitionDetailResp> update(@PathVariable long id,
                                                             @RequestBody UpdateDictionaryDefinitionReq request) {
        return ApiResult.ok(adminService.update(id, request));
    }

    /**
     * 删除字典定义并级联清理对应字典值。
     *
     * @param id 定义主键
     * @return 空结果
     */
    @DeleteMapping("/{id}")
    @Audited(action = "admin.dictionary_definition.deleted", targetType = "DICT_DEFINITION", targetIdParam = "id")
    @AdminFunction(function = "data-dictionary", operation = "delete")
    public ApiResult<Void> delete(@PathVariable long id) {
        adminService.delete(id);
        return ApiResult.ok();
    }
}
