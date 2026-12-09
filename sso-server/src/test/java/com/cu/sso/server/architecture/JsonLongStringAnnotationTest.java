package com.cu.sso.server.architecture;

import com.cu.sso.core.json.JsonLongString;
import com.cu.sso.server.admin.department.dto.CreateDepartmentRequest;
import com.cu.sso.server.admin.department.dto.UpdateDepartmentRequest;
import com.cu.sso.server.admin.user.dto.CreateUserRequest;
import com.cu.sso.server.admin.user.dto.UpdateUserRequest;
import com.cu.sso.user.directory.DepartmentAssignment;
import com.cu.sso.user.directory.DepartmentDetail;
import com.cu.sso.user.directory.DepartmentNode;
import com.cu.sso.user.directory.DepartmentSummary;
import com.cu.sso.user.directory.UserDetail;
import com.cu.sso.user.directory.UserSummary;
import com.cu.sso.user.directory.UserView;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Field;
import java.lang.reflect.RecordComponent;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 校验请求/返回 DTO 中所有 id / *Id 的 long 字段都标注了
 * {@link JsonLongString}，防止新增字段时漏标导致前端精度丢失。
 *
 * @author kewen
 * @since 2026-12-09
 */
class JsonLongStringAnnotationTest {

    private static final List<Class<?>> DTO_TYPES = List.of(
            UserSummary.class,
            UserDetail.class,
            DepartmentAssignment.class,
            DepartmentNode.class,
            DepartmentSummary.class,
            DepartmentDetail.class,
            UserView.class,
            CreateUserRequest.class,
            UpdateUserRequest.class,
            CreateDepartmentRequest.class,
            UpdateDepartmentRequest.class);

    @Test
    void allLongIdFieldsAreAnnotated() {
        int checked = 0;
        for (Class<?> type : DTO_TYPES) {
            if (type.isRecord()) {
                for (RecordComponent component : type.getRecordComponents()) {
                    if (isLongId(component.getName(), component.getType())) {
                        checked++;
                        assertThat(component.getAnnotation(JsonLongString.class))
                                .as("%s.%s must be annotated with @JsonLongString",
                                        type.getSimpleName(), component.getName())
                                .isNotNull();
                    }
                }
            } else {
                for (Field field : type.getDeclaredFields()) {
                    if (isLongId(field.getName(), field.getType())) {
                        checked++;
                        assertThat(field.getAnnotation(JsonLongString.class))
                                .as("%s.%s must be annotated with @JsonLongString",
                                        type.getSimpleName(), field.getName())
                                .isNotNull();
                    }
                }
            }
        }
        assertThat(checked).as("must inspect at least one long id field").isGreaterThan(10);
    }

    private boolean isLongId(String name, Class<?> type) {
        boolean idName = "id".equals(name) || name.endsWith("Id");
        boolean longType = type == long.class || type == Long.class || type == List.class;
        return idName && longType;
    }
}
