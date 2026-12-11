package com.cu.identityhub.kernel.architecture;

import com.cu.identityhub.core.json.JsonLongString;
import com.cu.identityhub.admin.department.dto.CreateDepartmentReq;
import com.cu.identityhub.admin.department.dto.UpdateDepartmentReq;
import com.cu.identityhub.admin.user.dto.CreateUserReq;
import com.cu.identityhub.admin.user.dto.UpdateUserReq;
import com.cu.identityhub.host.userdirectory.DepartmentAssignment;
import com.cu.identityhub.host.userdirectory.DepartmentDetail;
import com.cu.identityhub.host.userdirectory.DepartmentNode;
import com.cu.identityhub.host.userdirectory.DepartmentSummary;
import com.cu.identityhub.host.userdirectory.UserDetail;
import com.cu.identityhub.host.userdirectory.UserSummary;
import com.cu.identityhub.host.userdirectory.UserView;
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
            CreateUserReq.class,
            UpdateUserReq.class,
            CreateDepartmentReq.class,
            UpdateDepartmentReq.class);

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
