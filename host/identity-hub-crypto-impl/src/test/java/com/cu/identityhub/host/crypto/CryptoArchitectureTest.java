package com.cu.identityhub.host.crypto;

import com.tngtech.archunit.core.importer.ImportOption;
import com.tngtech.archunit.junit.AnalyzeClasses;
import com.tngtech.archunit.junit.ArchTest;
import com.tngtech.archunit.lang.ArchRule;

import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;

/**
 * 约束统一加密域边界：api 无框架依赖、公网契约不引用 internal 实现、实现不依赖业务域与插件。
 *
 * @author kewen
 * @since 2026-12-30
 */
@AnalyzeClasses(packages = "com.cu.identityhub.host.crypto", importOptions = ImportOption.DoNotIncludeTests.class)
class CryptoArchitectureTest {

    /** api 包只承载契约与值对象，不得依赖 Spring/MyBatis/Jackson/Servlet 或算法库。 */
    @ArchTest
    static final ArchRule apiMustStayFrameworkFree =
            noClasses()
                    .that().resideInAPackage("com.cu.identityhub.host.crypto..")
                    .and().resideOutsideOfPackage("com.cu.identityhub.host.crypto.internal..")
                    .should().dependOnClassesThat()
                    .resideInAnyPackage(
                            "org.springframework..",
                            "com.baomidou..",
                            "tools.jackson..",
                            "jakarta.servlet..",
                            "javax.sql..",
                            "org.bouncycastle..")
                    .allowEmptyShould(true);

    /** 公网可见的 api 类型不得引用 internal 实现。 */
    @ArchTest
    static final ArchRule publicApiMustNotDependOnInternal =
            noClasses()
                    .that().resideOutsideOfPackage("com.cu.identityhub.host.crypto.internal..")
                    .and().haveNameNotMatching(".*Test")
                    .should().dependOnClassesThat()
                    .resideInAPackage("com.cu.identityhub.host.crypto.internal..")
                    .allowEmptyShould(true);

    /**
     * 公共纯格式工具不得反向依赖对称/非对称/混合/签名实现包，保证可被各类算法安全复用。
     */
    @ArchTest
    static final ArchRule commonFormatMustStayIndependent =
            noClasses()
                    .that().resideInAPackage("com.cu.identityhub.host.crypto.internal.common..")
                    .should().dependOnClassesThat()
                    .resideInAnyPackage(
                            "com.cu.identityhub.host.crypto.internal.symmetric..",
                            "com.cu.identityhub.host.crypto.internal.asymmetric..",
                            "com.cu.identityhub.host.crypto.internal.hybrid..",
                            "com.cu.identityhub.host.crypto.internal.signature..")
                    .allowEmptyShould(true);

    /** 对称实现包不得依赖非对称实现包，反之亦然；两者只能共享 api 与 common。 */
    @ArchTest
    static final ArchRule symmetricMustNotDependOnAsymmetric =
            noClasses()
                    .that().resideInAPackage("com.cu.identityhub.host.crypto.internal.symmetric..")
                    .should().dependOnClassesThat()
                    .resideInAPackage("com.cu.identityhub.host.crypto.internal.asymmetric..")
                    .allowEmptyShould(true);

    /** 非对称实现包不得依赖对称实现包，保持两类算法与服务相互隔离。 */
    @ArchTest
    static final ArchRule asymmetricMustNotDependOnSymmetric =
            noClasses()
                    .that().resideInAPackage("com.cu.identityhub.host.crypto.internal.asymmetric..")
                    .should().dependOnClassesThat()
                    .resideInAPackage("com.cu.identityhub.host.crypto.internal.symmetric..")
                    .allowEmptyShould(true);

    /** 对称与非对称实现包不得反向依赖混合编排包，混合层是唯一允许同时依赖两侧的单向编排层。 */
    @ArchTest
    static final ArchRule symmetricAndAsymmetricMustNotDependOnHybrid =
            noClasses()
                    .that().resideInAnyPackage(
                            "com.cu.identityhub.host.crypto.internal.symmetric..",
                            "com.cu.identityhub.host.crypto.internal.asymmetric..")
                    .should().dependOnClassesThat()
                    .resideInAPackage("com.cu.identityhub.host.crypto.internal.hybrid..")
                    .allowEmptyShould(true);

    /** 加解密各实现包不得依赖签名实现包，签名能力必须与加解密能力保持独立。 */
    @ArchTest
    static final ArchRule encryptionFamiliesMustNotDependOnSignature =
            noClasses()
                    .that().resideInAnyPackage(
                            "com.cu.identityhub.host.crypto.internal.symmetric..",
                            "com.cu.identityhub.host.crypto.internal.asymmetric..",
                            "com.cu.identityhub.host.crypto.internal.hybrid..")
                    .should().dependOnClassesThat()
                    .resideInAPackage("com.cu.identityhub.host.crypto.internal.signature..")
                    .allowEmptyShould(true);

    /** 签名实现包不得依赖对称/非对称/混合实现包，签名能力只能共享 api 与 common。 */
    @ArchTest
    static final ArchRule signatureMustNotDependOnEncryptionFamilies =
            noClasses()
                    .that().resideInAPackage("com.cu.identityhub.host.crypto.internal.signature..")
                    .should().dependOnClassesThat()
                    .resideInAnyPackage(
                            "com.cu.identityhub.host.crypto.internal.symmetric..",
                            "com.cu.identityhub.host.crypto.internal.asymmetric..",
                            "com.cu.identityhub.host.crypto.internal.hybrid..")
                    .allowEmptyShould(true);

    /** 统一加密实现是被依赖的底座，不得反向依赖业务域、内核、应用端或插件。 */
    @ArchTest
    static final ArchRule implementationMustNotDependOnOtherModules =
            noClasses()
                    .that().resideInAPackage("com.cu.identityhub.host.crypto.internal..")
                    .should().dependOnClassesThat()
                    .resideInAnyPackage(
                            "com.cu.identityhub.host.userdirectory..",
                            "com.cu.identityhub.host.permission..",
                            "com.cu.identityhub.host.application..",
                            "com.cu.identityhub.host.authentication..",
                            "com.cu.identityhub.host.notification..",
                            "com.cu.identityhub.host.dictionary..",
                            "com.cu.identityhub.host.audit..",
                            "com.cu.identityhub.host.file..",
                            "com.cu.identityhub.kernel..",
                            "com.cu.identityhub.admin..",
                            "com.cu.identityhub.portal..",
                            "com.cu.identityhub.plugin..")
                    .allowEmptyShould(true);
}
