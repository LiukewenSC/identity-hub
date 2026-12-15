package com.cu.identityhub.admin.security;

import java.lang.reflect.Method;
import java.net.URL;
import java.util.ArrayList;
import java.util.List;
import org.springframework.beans.factory.config.BeanDefinition;
import org.springframework.context.annotation.ClassPathScanningCandidateComponentProvider;
import org.springframework.core.type.filter.AnnotationTypeFilter;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 测试用扫描助手：发现管理端全部控制器方法及其功能标注，供守卫测试复用。
 *
 * @author kewen
 * @since 2026-12-15
 */
final class AdminFunctionScan {

    private AdminFunctionScan() {
    }

    /** 一个被扫描到的接口：控制器类名、方法名与标注（未标注时功能为空）。 */
    record ScannedEndpoint(String className, String methodName, String function, String operation) {
    }

    /** 扫描管理端包下全部 @RestController 的映射方法（排除测试类与嵌套类）。 */
    static List<ScannedEndpoint> scan() {
        ClassPathScanningCandidateComponentProvider provider =
                new ClassPathScanningCandidateComponentProvider(false);
        provider.addIncludeFilter(new AnnotationTypeFilter(RestController.class));
        List<ScannedEndpoint> result = new ArrayList<>();
        for (BeanDefinition definition : provider.findCandidateComponents("com.cu.identityhub.admin")) {
            String className = definition.getBeanClassName();
            if (className == null || className.contains("$")) {
                continue;
            }
            Class<?> type;
            try {
                type = Class.forName(className);
            } catch (ClassNotFoundException ex) {
                throw new IllegalStateException("controller class not loadable: " + className, ex);
            }
            if (isTestClass(type)) {
                continue;
            }
            for (Method method : type.getDeclaredMethods()) {
                if (!isMappingMethod(method)) {
                    continue;
                }
                AdminFunction annotation = method.getAnnotation(AdminFunction.class);
                result.add(new ScannedEndpoint(className, method.getName(),
                        annotation == null ? null : annotation.function(),
                        annotation == null ? null : annotation.operation()));
            }
        }
        return result;
    }

    private static boolean isMappingMethod(Method method) {
        return method.isAnnotationPresent(GetMapping.class)
                || method.isAnnotationPresent(PostMapping.class)
                || method.isAnnotationPresent(PutMapping.class)
                || method.isAnnotationPresent(PatchMapping.class)
                || method.isAnnotationPresent(DeleteMapping.class)
                || method.isAnnotationPresent(RequestMapping.class);
    }

    private static boolean isTestClass(Class<?> type) {
        URL location = type.getProtectionDomain().getCodeSource() == null
                ? null : type.getProtectionDomain().getCodeSource().getLocation();
        return location != null && location.getPath().replace('\\', '/').contains("test-classes");
    }
}
