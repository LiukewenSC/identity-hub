package com.cu.identityhub.host.permission;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.node.ArrayNode;
import tools.jackson.databind.node.ObjectNode;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * 功能操作目录的 JSON 编解码与校验。
 *
 * @author kewen
 * @since 2026-12-10
 */
public final class OperationCatalogCodec {

    /** JSON 处理器。 */
    private final ObjectMapper objectMapper;

    public OperationCatalogCodec(ObjectMapper objectMapper) {
        this.objectMapper = objectMapper;
    }

    /**
     * 解析操作目录；空白输入返回空列表。
     *
     * @param json 操作目录 JSON
     * @return 规范化后的操作列表
     * @throws PermissionException JSON 结构或操作码非法时抛出
     */
    public List<FunctionOperation> parse(String json) {
        if (json == null || json.isBlank()) {
            return List.of();
        }
        JsonNode node;
        try {
            node = objectMapper.readTree(json);
        } catch (RuntimeException e) {
            throw invalid("operations", "INVALID_JSON");
        }
        if (!node.isArray()) {
            throw invalid("operations", "ARRAY_REQUIRED");
        }
        List<FunctionOperation> operations = new ArrayList<>();
        for (JsonNode item : node) {
            if (!item.isObject()) {
                throw invalid("operations", "OBJECT_REQUIRED");
            }
            JsonNode codeNode = item.get("code");
            if (codeNode == null || !codeNode.isTextual()) {
                throw invalid("operations.code", "REQUIRED");
            }
            String code = codeNode.asText();
            if ("*".equals(code)) {
                throw invalid("operations.code", "WILDCARD_NOT_ALLOWED");
            }
            AuthzCode.requireValid(code, "operations.code");
            String name = textOrNull(item.get("name"));
            String endpoint = textOrNull(item.get("endpoint"));
            operations.add(new FunctionOperation(code, name == null || name.isBlank() ? code : name, endpoint));
        }
        return normalize(operations);
    }

    /**
     * 校验并规范化操作目录。
     *
     * @param operations 操作目录
     * @return 规范化后的不可变列表
     * @throws PermissionException 操作码重复或非法时抛出
     */
    public List<FunctionOperation> normalize(List<FunctionOperation> operations) {
        if (operations == null) {
            return List.of();
        }
        Set<String> codes = new HashSet<>();
        List<FunctionOperation> normalized = new ArrayList<>(operations.size());
        for (FunctionOperation operation : operations) {
            if (operation == null) {
                throw invalid("operations", "NULL_ITEM");
            }
            String code = operation.code();
            if ("*".equals(code)) {
                throw invalid("operations.code", "WILDCARD_NOT_ALLOWED");
            }
            AuthzCode.requireValid(code, "operations.code");
            if (!codes.add(code)) {
                throw invalid("operations.code", "DUPLICATE");
            }
            String name = operation.name() == null || operation.name().isBlank() ? code : operation.name();
            normalized.add(new FunctionOperation(code, name, operation.endpoint()));
        }
        return List.copyOf(normalized);
    }

    /**
     * 序列化操作目录。
     *
     * @param operations 操作目录
     * @return JSON 文本
     * @throws PermissionException 操作码非法时抛出
     */
    public String serialize(List<FunctionOperation> operations) {
        List<FunctionOperation> normalized = normalize(operations);
        ArrayNode array = objectMapper.createArrayNode();
        for (FunctionOperation operation : normalized) {
            ObjectNode item = objectMapper.createObjectNode();
            item.put("code", operation.code());
            item.put("name", operation.name());
            if (operation.endpoint() != null) {
                item.put("endpoint", operation.endpoint());
            }
            array.add(item);
        }
        return objectMapper.writeValueAsString(array);
    }

    /**
     * 判断操作目录是否包含指定操作码。
     *
     * @param operations    操作目录
     * @param operationCode 操作码
     * @return 包含返回 true
     */
    public boolean containsOperation(List<FunctionOperation> operations, String operationCode) {
        return operations != null && operations.stream()
                .anyMatch(operation -> operation.code().equals(operationCode));
    }

    private String textOrNull(JsonNode node) {
        return node == null || node.isNull() ? null : node.asText();
    }

    private PermissionException invalid(String field, String error) {
        return new PermissionException(PermissionSystemErrors.INVALID_OPERATION, field,
                field + ": " + error);
    }
}
