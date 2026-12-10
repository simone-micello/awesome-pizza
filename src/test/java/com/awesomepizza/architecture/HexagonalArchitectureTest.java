package com.awesomepizza.architecture;

import com.tngtech.archunit.core.importer.ImportOption;
import com.tngtech.archunit.junit.AnalyzeClasses;
import com.tngtech.archunit.junit.ArchTest;
import com.tngtech.archunit.lang.ArchRule;

import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.classes;
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;

@AnalyzeClasses(packages = "com.awesomepizza", importOptions = ImportOption.DoNotIncludeTests.class)
class HexagonalArchitectureTest {

    @ArchTest
    static final ArchRule domain_must_remain_pure_java_without_framework_or_adapter_dependencies =
            classes()
                    .that().resideInAPackage("..domain..")
                    .should().onlyDependOnClassesThat()
                    .resideInAnyPackage("java..", "com.awesomepizza.order.domain..");

    @ArchTest
    static final ArchRule application_must_not_depend_on_adapters_jpa_or_security =
            noClasses()
                    .that().resideInAPackage("..application..")
                    .should().dependOnClassesThat()
                    .resideInAnyPackage("..adapter..", "jakarta.persistence..", "org.hibernate..", "org.springframework.security..");

    @ArchTest
    static final ArchRule inbound_adapters_must_not_bypass_ports_into_outbound_adapters_or_services =
            noClasses()
                    .that().resideInAPackage("..adapter.in..")
                    .should().dependOnClassesThat()
                    .resideInAnyPackage("..adapter.out..", "..application.service..");

    @ArchTest
    static final ArchRule outbound_adapters_must_not_depend_on_inbound_adapters_or_services =
            noClasses()
                    .that().resideInAPackage("..adapter.out..")
                    .should().dependOnClassesThat()
                    .resideInAnyPackage("..adapter.in..", "..application.service..");
}
