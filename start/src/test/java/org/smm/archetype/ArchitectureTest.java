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
import org.smm.archetype.adapter.checkout.CheckoutController;
import org.smm.archetype.adapter.order.OrderController;
import org.smm.archetype.domain.inventory.Stock;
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
                .isGreaterThanOrEqualTo(30);
        assertThat(imported.get(Order.class)).as("domain.order sentinel").isNotNull();
        assertThat(imported.get(Stock.class)).as("domain.inventory sentinel").isNotNull();
        assertThat(imported.get(OrderController.class)).as("adapter.order sentinel").isNotNull();
        assertThat(imported.get(CheckoutController.class)).as("adapter.checkout sentinel").isNotNull();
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
    void infrastructureDependsOnlyOnDomainAppAndSpringJdbc() {
        classes().that().resideInAPackage("..infrastructure..")
                .should().onlyDependOnClassesThat()
                .resideInAnyPackage("java..", "..infrastructure..", "..domain..", "..app..",
                        "org.springframework..")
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
    void domainContextsDoNotDependOnEachOther() {
        noClasses().that().resideInAPackage("..domain.order..")
                .should().dependOnClassesThat().resideInAPackage("..domain.inventory..")
                .check(imported);
        noClasses().that().resideInAPackage("..domain.inventory..")
                .should().dependOnClassesThat().resideInAPackage("..domain.order..")
                .check(imported);
    }

    @Test
    void orderAndInventoryDoNotCallEachOtherDirectly() {
        noClasses().that().resideInAPackage("..app.order..")
                .should().dependOnClassesThat().resideInAnyPackage("..app.inventory..", "..domain.inventory..")
                .check(imported);
        noClasses().that().resideInAPackage("..app.inventory..")
                .should().dependOnClassesThat().resideInAPackage("..app.order..")
                .check(imported);
    }

    @Test
    void checkoutIsTheOnlyCrossContextOrchestrator() {
        noClasses().that().resideInAPackage("..app.checkout..")
                .should().dependOnClassesThat().resideInAnyPackage("..app.inventory..", "..domain.inventory..")
                .check(imported);
        noClasses().that().resideInAnyPackage("..app.order..", "..app.inventory..")
                .should().dependOnClassesThat().resideInAPackage("..app.checkout..")
                .check(imported);
    }

    @Test
    void modulesHaveNoCycles() {
        slices().matching("org.smm.archetype.(*)..")
                .should().beFreeOfCycles()
                .check(imported);
    }
}
