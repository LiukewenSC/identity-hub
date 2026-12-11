package com.cu.identityhub.kernel.architecture;

import com.tngtech.archunit.core.domain.JavaClass;
import com.tngtech.archunit.core.domain.JavaClasses;
import com.tngtech.archunit.core.importer.ClassFileImporter;
import com.tngtech.archunit.core.importer.ImportOption;
import org.junit.jupiter.api.Test;

import java.lang.reflect.GenericArrayType;
import java.lang.reflect.Method;
import java.lang.reflect.ParameterizedType;
import java.lang.reflect.Type;
import java.lang.reflect.WildcardType;
import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 校验 HTTP 与持久化边界的类型归属：Controller 方法签名不得出现库读模型、
 * 库 Command 或宿主内部 Result；Repository 接口不得暴露 Entity 或 Row。
 * 字节码依赖无法区分签名与方法体内的合法引用，故用反射检查声明签名。
 *
 * @author kewen
 * @since 2026-12-10
 */
class PojoNamingBoundaryTest {

    @Test
    void controllerSignaturesMustNotExposeLibraryOrServiceResultTypes() throws Exception {
        JavaClasses imported = importServerClasses();
        List<String> violations = new ArrayList<>();
        for (JavaClass javaClass : imported) {
            if (!javaClass.getSimpleName().endsWith("Controller")) {
                continue;
            }
            Class<?> controller = Class.forName(javaClass.getName());
            for (Method method : controller.getDeclaredMethods()) {
                // 仅检查公开 handler 签名；私有映射辅助方法合法接收库类型作转换入参。
                if (!java.lang.reflect.Modifier.isPublic(method.getModifiers())) {
                    continue;
                }
                collectForbidden(method.getGenericReturnType(), controller, method, violations);
                for (Type parameterType : method.getGenericParameterTypes()) {
                    collectForbidden(parameterType, controller, method, violations);
                }
            }
        }
        assertThat(violations).isEmpty();
    }

    @Test
    void repositoryInterfacesMustNotExposeEntityOrRow() throws Exception {
        JavaClasses imported = importServerClasses();
        List<String> violations = new ArrayList<>();
        for (JavaClass javaClass : imported) {
            // Mapper 接口合法暴露 Entity，只约束仓储接口本身（repository 包下、非 mapper 子包）。
            if (!javaClass.isInterface() || !javaClass.getPackageName().contains(".repository")
                    || javaClass.getPackageName().contains(".mapper")
                    || javaClass.getSimpleName().endsWith("Mapper")) {
                continue;
            }
            Class<?> repository = Class.forName(javaClass.getName());
            for (Method method : repository.getDeclaredMethods()) {
                collectRepositoryForbidden(method.getGenericReturnType(), repository, method, violations);
                for (Type parameterType : method.getGenericParameterTypes()) {
                    collectRepositoryForbidden(parameterType, repository, method, violations);
                }
            }
        }
        assertThat(violations).isEmpty();
    }

    private static JavaClasses importServerClasses() {
        return new ClassFileImporter()
                .withImportOption(new ImportOption.DoNotIncludeTests())
                .importPackages("com.cu.identityhub.kernel");
    }

    private static void collectForbidden(Type type, Class<?> owner, Method method, List<String> violations) {
        for (Class<?> raw : rawTypes(type)) {
            if (isForbiddenControllerType(raw)) {
                violations.add(owner.getSimpleName() + "." + method.getName()
                        + " exposes " + raw.getName());
            }
        }
    }

    private static void collectRepositoryForbidden(Type type, Class<?> owner, Method method,
                                                   List<String> violations) {
        for (Class<?> raw : rawTypes(type)) {
            if (raw.getSimpleName().endsWith("Entity") || raw.getSimpleName().endsWith("Row")) {
                violations.add(owner.getSimpleName() + "." + method.getName()
                        + " exposes " + raw.getName());
            }
        }
    }

    private static boolean isForbiddenControllerType(Class<?> raw) {
        String name = raw.getName();
        String simple = raw.getSimpleName();
        boolean libraryReadOrCommand = (name.startsWith("com.cu.identityhub.host.userdirectory.")
                || name.startsWith("com.cu.identityhub.host.permission."))
                && (simple.endsWith("Command") || simple.endsWith("View")
                || simple.endsWith("Detail") || simple.endsWith("Summary")
                || simple.endsWith("Page") || simple.endsWith("Preview")
                || simple.endsWith("Node"));
        boolean serviceResult = name.startsWith("com.cu.identityhub.kernel.") && name.contains(".service.")
                && simple.endsWith("Result");
        return libraryReadOrCommand || serviceResult;
    }

    private static List<Class<?>> rawTypes(Type type) {
        List<Class<?>> result = new ArrayList<>();
        collectRaw(type, result);
        return result;
    }

    private static void collectRaw(Type type, List<Class<?>> result) {
        if (type instanceof Class<?> clazz) {
            result.add(clazz);
            if (clazz.isArray()) {
                collectRaw(clazz.getComponentType(), result);
            }
        } else if (type instanceof ParameterizedType parameterized) {
            collectRaw(parameterized.getRawType(), result);
            for (Type argument : parameterized.getActualTypeArguments()) {
                collectRaw(argument, result);
            }
        } else if (type instanceof WildcardType wildcard) {
            for (Type bound : wildcard.getUpperBounds()) {
                collectRaw(bound, result);
            }
        } else if (type instanceof GenericArrayType genericArray) {
            collectRaw(genericArray.getGenericComponentType(), result);
        }
    }
}
