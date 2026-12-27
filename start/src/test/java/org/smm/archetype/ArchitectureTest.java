package org.smm.archetype;

import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.classes;
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;
import static com.tngtech.archunit.library.dependencies.SlicesRuleDefinition.slices;
import static org.assertj.core.api.Assertions.assertThat;

import com.tngtech.archunit.core.domain.JavaClasses;
import com.tngtech.archunit.core.importer.ClassFileImporter;
import com.tngtech.archunit.core.importer.ImportOption;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.springframework.transaction.annotation.Transactional;
import org.smm.archetype.adapter.order.OrderController;
import org.smm.archetype.domain.order.Order;

/**
 * Executable architecture rules. If one of these fails, fix the code rather than
 * weakening the rule. The import-count assertion prevents a silent partial import.
 */
class ArchitectureTest {

    private static JavaClasses imported;

    @BeforeAll
    static void importClasses() {
        imported = new ClassFileImporter()
                .withImportOption(ImportOption.Predefined.DO_NOT_INCLUDE_TESTS)
                .importPackages("org.smm.archetype");

        // ArchUnit only logs a WARN when a class file cannot be read; assert instead.
        assertThat(imported.size())
                .as("architecture classes imported (did a module drop off the classpath?)")
                .isGreaterThanOrEqualTo(15);
        assertThat(imported.get(Order.class)).as("domain sentinel").isNotNull();
        assertThat(imported.get(OrderController.class)).as("adapter sentinel").isNotNull();
    }

    @Test
    void domainDependsOnlyOnTheJdkAndItself() {
        classes().that().resideInAPackage("..domain..")
                .should().onlyDependOnClassesThat().resideInAnyPackage("java..", "..domain..")
                .check(imported);
    }

    @Test
    void appDependsOnlyOnDomainAndSpringAnnotations() {
        classes().that().resideInAPackage("..app..")
                .should().onlyDependOnClassesThat()
                .resideInAnyPackage("java..", "..app..", "..domain..", "org.springframework..")
                .check(imported);
    }

    @Test
    void adapterDependsOnlyOnApplicationAndSpringWeb() {
        classes().that().resideInAPackage("..adapter..")
                .should().onlyDependOnClassesThat()
                .resideInAnyPackage("java..", "..adapter..", "..app..", "..domain..",
                        "org.springframework..", "jakarta..")
                .check(imported);
    }

    @Test
    void infrastructureDependsOnlyOnDomainAndSpringJdbc() {
        classes().that().resideInAPackage("..infrastructure..")
                .should().onlyDependOnClassesThat()
                .resideInAnyPackage("java..", "..infrastructure..", "..domain..", "org.springframework..")
                .check(imported);
    }

    @Test
    void applicationAndAdapterNeverDependOnInfrastructure() {
        noClasses().that().resideInAnyPackage("..app..", "..adapter..")
                .should().dependOnClassesThat().resideInAPackage("..infrastructure..")
                .check(imported);
    }

    @Test
    void domainIsNotTransactional() {
        classes().that().resideInAPackage("..domain..")
                .should().notBeAnnotatedWith(Transactional.class)
                .check(imported);
    }

    @Test
    void modulesHaveNoCycles() {
        slices().matching("org.smm.archetype.(*)..")
                .should().beFreeOfCycles()
                .check(imported);
    }
}
