package com.cu.identityhub.host.permission.internal;

import com.cu.identityhub.host.permission.AuthzCode;
import com.cu.identityhub.host.permission.CreateFunctionCommand;
import com.cu.identityhub.host.permission.FunctionService;
import com.cu.identityhub.host.permission.FunctionView;
import com.cu.identityhub.host.permission.OperationCatalogCodec;
import com.cu.identityhub.host.permission.PermissionException;
import com.cu.identityhub.host.permission.PermissionSystemErrors;
import com.cu.identityhub.host.permission.UpdateFunctionCommand;
import com.cu.identityhub.host.permission.internal.repository.AuthzRepository;
import org.springframework.dao.DuplicateKeyException;

import java.util.List;

/**
 * 功能资源管理的默认实现：扁平资源、操作目录 JSON 和软删除。
 *
 * @author kewen
 * @since 2026-12-10
 */
public final class DefaultFunctionService implements FunctionService {

    /** 授权仓储。 */
    private final AuthzRepository repository;

    /** 操作目录编解码器。 */
    private final OperationCatalogCodec operationCodec;

    public DefaultFunctionService(AuthzRepository repository, OperationCatalogCodec operationCodec) {
        this.repository = repository;
        this.operationCodec = operationCodec;
    }

    @Override
    public List<FunctionView> list(long systemId, boolean includeDeleted) {
        requireSystem(systemId);
        return repository.listFunctions(systemId, includeDeleted);
    }

    @Override
    public FunctionView get(long systemId, long functionId) {
        requireSystem(systemId);
        return repository.findFunction(systemId, functionId)
                .orElseThrow(() -> functionNotFound(functionId));
    }

    @Override
    public FunctionView create(long systemId, CreateFunctionCommand command) {
        requireSystem(systemId);
        if (command == null) {
            throw invalid("request", "REQUIRED");
        }
        String code = AuthzCode.requireValid(command.code(), "code");
        String name = Validation.requireText(command.name(), "name", 128);
        String description = Validation.optionalText(command.description(), "description", 255);
        String operations = operationCodec.serialize(command.operations());
        if (repository.existsFunctionCode(systemId, code)) {
            throw new PermissionException(PermissionSystemErrors.FUNCTION_ALREADY_EXISTS,
                    "code", "code: ALREADY_EXISTS");
        }
        try {
            return repository.insertFunction(systemId,
                    new CreateFunctionCommand(code, name, description, operationCodec.normalize(command.operations())),
                    operations);
        } catch (DuplicateKeyException e) {
            // 先查后插存在竞态窗口，并发重复提交由唯一键兜底，统一映射为既有已存在业务错误而非 500。
            throw new PermissionException(PermissionSystemErrors.FUNCTION_ALREADY_EXISTS,
                    "code", "code: ALREADY_EXISTS");
        }
    }

    @Override
    public FunctionView update(long systemId, long functionId, UpdateFunctionCommand command) {
        FunctionView current = get(systemId, functionId);
        if (current.deleted()) {
            throw functionNotFound(functionId);
        }
        if (command == null) {
            throw invalid("request", "REQUIRED");
        }
        String name = Validation.requireText(command.name(), "name", 128);
        String description = Validation.optionalText(command.description(), "description", 255);
        String operations = operationCodec.serialize(command.operations());
        repository.updateFunction(systemId, functionId, name, description, operations, current.enabled());
        return get(systemId, functionId);
    }

    @Override
    public FunctionView setEnabled(long systemId, long functionId, boolean enabled) {
        FunctionView current = get(systemId, functionId);
        if (current.deleted()) {
            throw functionNotFound(functionId);
        }
        repository.setFunctionEnabled(systemId, functionId, enabled);
        return get(systemId, functionId);
    }

    @Override
    public void delete(long systemId, long functionId) {
        FunctionView current = get(systemId, functionId);
        if (current.deleted()) {
            return;
        }
        repository.softDeleteFunction(systemId, functionId);
    }

    private void requireSystem(long systemId) {
        if (repository.findPermissionSystem(systemId).isEmpty()) {
            throw new PermissionException(PermissionSystemErrors.PERMISSION_SYSTEM_NOT_FOUND,
                    "systemId", "systemId: NOT_FOUND");
        }
    }

    private PermissionException functionNotFound(long functionId) {
        return new PermissionException(PermissionSystemErrors.FUNCTION_NOT_FOUND,
                "functionId", "functionId: " + functionId + " NOT_FOUND");
    }

    private PermissionException invalid(String field, String error) {
        return new PermissionException(PermissionSystemErrors.INVALID_FIELD, field,
                field + ": " + error);
    }
}
