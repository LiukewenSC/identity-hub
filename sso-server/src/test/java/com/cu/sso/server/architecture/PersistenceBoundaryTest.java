package com.cu.sso.server.architecture;

import com.tngtech.archunit.core.importer.ImportOption;
import com.tngtech.archunit.junit.AnalyzeClasses;
import com.tngtech.archunit.junit.ArchTest;
import com.tngtech.archunit.lang.ArchRule;

import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;

/**
 * 约束 MyBatis 实体和 Mapper 只停留在各功能的 repository 包内，
 * 不得泄漏到 api、service、domain、admin 或插件适配层。
 *
 * @author kewen
 * @since 2026-12-09
 */
@AnalyzeClasses(packages = "com.cu.sso.server", importOptions = ImportOption.DoNotIncludeTests.class)
class PersistenceBoundaryTest {

    @ArchTest
    static final ArchRule mybatisTypesMustStayInRepository =
            noClasses()
                    .that().resideOutsideOfPackage("com.cu.sso.server..repository..")
                    .and().haveNameNotMatching(".*(Test|TestSupport)")
                    .should().dependOnClassesThat()
                    .resideInAnyPackage(
                            "com.cu.sso.server..repository.mybatis.entity..",
                            "com.cu.sso.server..repository.mybatis.mapper..")
                    .allowEmptyShould(true);
}
