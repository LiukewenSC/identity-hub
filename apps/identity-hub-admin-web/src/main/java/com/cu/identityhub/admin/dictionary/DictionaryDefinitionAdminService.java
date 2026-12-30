package com.cu.identityhub.admin.dictionary;

import com.cu.identityhub.admin.dictionary.dto.CreateDictionaryDefinitionReq;
import com.cu.identityhub.admin.dictionary.dto.DictionaryDefinitionDetailResp;
import com.cu.identityhub.admin.dictionary.dto.DictionaryDefinitionItemResp;
import com.cu.identityhub.admin.dictionary.dto.DictionaryDefinitionPageResp;
import com.cu.identityhub.admin.dictionary.dto.UpdateDictionaryDefinitionReq;
import com.cu.identityhub.host.dictionary.CreateDictionaryDefinitionCommand;
import com.cu.identityhub.host.dictionary.DictionaryDefinitionPage;
import com.cu.identityhub.host.dictionary.DictionaryDefinitionQuery;
import com.cu.identityhub.host.dictionary.DictionaryDefinitionService;
import com.cu.identityhub.host.dictionary.DictionaryDefinitionView;
import com.cu.identityhub.host.dictionary.UpdateDictionaryDefinitionCommand;
import org.springframework.stereotype.Service;

import java.util.List;

/**
 * 数据字典定义管理端编排：把管理端 Req/Resp 与字典域命令/视图互转，线格式归管理端所有。
 *
 * @author kewen
 * @since 2026-12-30
 */
@Service
public class DictionaryDefinitionAdminService {

    /** 数据字典定义服务。 */
    private final DictionaryDefinitionService definitionService;

    /**
     * 创建管理端服务。
     *
     * @param definitionService 数据字典定义服务
     */
    public DictionaryDefinitionAdminService(DictionaryDefinitionService definitionService) {
        this.definitionService = definitionService;
    }

    /**
     * 查询字典定义列表，可按类型过滤。
     *
     * @param type 目标类型，可为空
     * @return 定义列表项
     */
    public List<DictionaryDefinitionItemResp> list(String type) {
        return definitionService.list(type).stream()
                .map(DictionaryDefinitionAdminService::toItemResp)
                .toList();
    }

    /**
     * 分页查询字典定义，可按类型过滤。
     *
     * @param type 目标类型，可为空
     * @param page 页码
     * @param size 每页大小
     * @return 定义分页响应
     */
    public DictionaryDefinitionPageResp page(String type, Integer page, Integer size) {
        DictionaryDefinitionPage result = definitionService.page(new DictionaryDefinitionQuery(type, page, size));
        List<DictionaryDefinitionItemResp> items = result.items() == null ? List.of()
                : result.items().stream().map(DictionaryDefinitionAdminService::toItemResp).toList();
        return new DictionaryDefinitionPageResp(items, result.total(), result.page(), result.size());
    }

    /**
     * 新增字典定义。
     *
     * @param request 新增请求
     * @return 新建定义详情响应
     */
    public DictionaryDefinitionDetailResp create(CreateDictionaryDefinitionReq request) {
        CreateDictionaryDefinitionCommand command = request == null ? null
                : new CreateDictionaryDefinitionCommand(
                        request.type(), request.code(), request.name(), request.valueType(),
                        request.maxLength(), request.maxValue(), request.options(), request.storageEncrypted(),
                        request.displayEncrypted(), request.maskConfig(),
                        request.defaultValue(), request.remark());
        return toDetailResp(definitionService.create(command));
    }

    /**
     * 修改字典定义可编辑字段。
     *
     * @param id      定义主键
     * @param request 修改请求
     * @return 修改后的定义详情响应
     */
    public DictionaryDefinitionDetailResp update(long id, UpdateDictionaryDefinitionReq request) {
        UpdateDictionaryDefinitionCommand command = request == null ? null
                : new UpdateDictionaryDefinitionCommand(
                        request.name(), request.remark(), request.maxLength(), request.maxValue(),
                        request.options(), request.displayEncrypted(), request.maskConfig(),
                        request.defaultValue());
        return toDetailResp(definitionService.update(id, command));
    }

    /**
     * 删除字典定义并级联清理其值。
     *
     * @param id 定义主键
     */
    public void delete(long id) {
        definitionService.delete(id);
    }

    private static DictionaryDefinitionItemResp toItemResp(DictionaryDefinitionView view) {
        return new DictionaryDefinitionItemResp(
                view.id(), view.type(), view.code(), view.name(), view.valueType(),
                view.maxLength(), view.maxValue(), view.options(), view.storageEncrypted(),
                view.displayEncrypted(), view.maskConfig(), view.defaultValue(),
                view.remark(), view.createdAt(), view.updatedAt());
    }

    private static DictionaryDefinitionDetailResp toDetailResp(DictionaryDefinitionView view) {
        return new DictionaryDefinitionDetailResp(
                view.id(), view.type(), view.code(), view.name(), view.valueType(),
                view.maxLength(), view.maxValue(), view.options(), view.storageEncrypted(),
                view.displayEncrypted(), view.maskConfig(), view.defaultValue(),
                view.remark(), view.createdAt(), view.updatedAt());
    }
}
