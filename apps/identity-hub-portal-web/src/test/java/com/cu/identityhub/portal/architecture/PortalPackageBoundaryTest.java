package com.cu.identityhub.portal.architecture;

import com.tngtech.archunit.core.importer.ImportOption;
import com.tngtech.archunit.junit.AnalyzeClasses;
import com.tngtech.archunit.junit.ArchTest;
import com.tngtech.archunit.lang.ArchRule;

import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;

/**
 * 约束用户端模块边界：用户端主代码只能依赖各域 api 与内核 api，
 * 不得穿透到任何域 impl 的内部持久化类型。
 *
 * @author kewen
 * @since 2026-12-11
 */
@AnalyzeClasses(packages = {"com.cu.identityhub.portal", "com.cu.identityhub.kernel"},
        importOptions = ImportOption.DoNotIncludeTests.class)
class PortalPackageBoundaryTest {

    /** 用户端主代码不得依赖任何宿主域或平台能力 impl 的内部包。 */
    @ArchTest
    static final ArchRule portalMustNotDependOnDomainInternal =
            noClasses()
                    .that().resideInAPackage("com.cu.identityhub.portal..")
                    .should().dependOnClassesThat()
                    .resideInAnyPackage(
                            "com.cu.identityhub.cache.internal..",
                            "com.cu.identityhub.mq.internal..",
                            "com.cu.identityhub.crypto.internal..",
                            "com.cu.identityhub.file.internal..",
                            "com.cu.identityhub.host..internal..",
                            "com.cu.identityhub.host..repository..",
                            "com.cu.identityhub.host..entity..",
                            "com.cu.identityhub.host..mapper..")
                    .allowEmptyShould(true);
}
