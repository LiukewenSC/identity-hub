package com.cu.identityhub.kernel.architecture;

import com.tngtech.archunit.core.importer.ImportOption;
import com.tngtech.archunit.junit.AnalyzeClasses;
import com.tngtech.archunit.junit.ArchTest;
import com.tngtech.archunit.lang.ArchRule;

import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.classes;
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;

/**
 * 约束 MyBatis 实体和 Mapper 的停留位置与 dto 命名：
 * 实体位于各功能功能级 entity 包、Mapper 位于 repository.mybatis.mapper 包，
 * 二者不得泄漏到 api、service、domain、admin 或插件适配层；宿主 dto 类型必须使用 Req/Resp 后缀。
 *
 * @author kewen
 * @since 2026-12-09
 */
@AnalyzeClasses(packages = "com.cu.identityhub.kernel", importOptions = ImportOption.DoNotIncludeTests.class)
class PersistenceBoundaryTest {

    @ArchTest
    static final ArchRule mybatisTypesMustStayInRepository =
            noClasses()
                    .that().resideOutsideOfPackages(
                            "com.cu.identityhub.kernel..repository..",
                            "com.cu.identityhub.kernel..entity..")
                    .and().haveNameNotMatching(".*(Test|TestSupport)")
                    .should().dependOnClassesThat()
                    .resideInAnyPackage(
                            "com.cu.identityhub.kernel..entity..",
                            "com.cu.identityhub.kernel..repository.mybatis.mapper..")
                    .allowEmptyShould(true);

    /** 宿主 dto 包中的公开类型必须以 Req 或 Resp 结尾，形状词（Detail/Summary/Item 等）只能作中缀。 */
    @ArchTest
    static final ArchRule dtoTypesMustUseReqOrRespSuffix =
            classes()
                    .that().resideInAPackage("..dto..")
                    .and().arePublic()
                    .should().haveNameMatching(".*(Req|Resp)$")
                    .allowEmptyShould(true);

    /** 全仓禁用 *Dto 后缀（宿主边界统一用 Req/Resp 家族）。 */
    @ArchTest
    static final ArchRule dtoSuffixMustNotBeUsed =
            classes()
                    .that().haveSimpleNameEndingWith("Dto")
                    .should().resideInAPackage("com.cu.identityhub.kernel.__no_dto_suffix__")
                    .allowEmptyShould(true);
}
