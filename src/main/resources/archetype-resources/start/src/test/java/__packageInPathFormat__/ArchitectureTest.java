package ${package};

import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.classes;
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;
import static com.tngtech.archunit.library.dependencies.SlicesRuleDefinition.slices;
import static org.assertj.core.api.Assertions.assertThat;

import com.tngtech.archunit.base.DescribedPredicate;
import com.tngtech.archunit.core.domain.Dependency;
import com.tngtech.archunit.core.domain.JavaClass;
import com.tngtech.archunit.core.domain.JavaClasses;
import com.tngtech.archunit.core.domain.JavaMethod;
import com.tngtech.archunit.core.domain.JavaModifier;
import com.tngtech.archunit.core.importer.ClassFileImporter;
import com.tngtech.archunit.lang.ArchCondition;
import com.tngtech.archunit.lang.ConditionEvents;
import com.tngtech.archunit.lang.SimpleConditionEvent;
import java.io.BufferedReader;
import java.io.File;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import java.util.stream.StreamSupport;
import javax.xml.parsers.DocumentBuilderFactory;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.transaction.annotation.Transactional;
import org.w3c.dom.Document;
import org.w3c.dom.NodeList;

/**
 * Executable architecture policy. Package roles are generic: no rule names a business
 * context, so a new context is covered as soon as it follows the package conventions.
 *
 * <p>Contexts are the first segment below each layer: {@code domain.<context>},
 * {@code app.<context>}, {@code infrastructure.<context>}. Cross-context application
 * coordination lives only in {@code app.workflow}; cross-context calls only in
 * {@code infrastructure.integration}; plain {@code @Value} configuration adapters only in
 * {@code infrastructure.config}; published facts only in {@code domain.<context>.event}.
 */
class ArchitectureTest {

    private static final String BASE = ArchitectureTest.class.getPackageName();

    private static JavaClasses imported;
    private static List<String> integrationSdkPackages;

    @BeforeAll
    static void importClasses() throws Exception {
        integrationSdkPackages = loadIntegrationSdkPackages();
        imported = new ClassFileImporter().importPaths(reactorClassDirectories());

        // ArchUnit only logs WARN for unreadable class files; require an exact match with
        // every compiled main class in every reactor module, including classes outside BASE.
        Set<String> expected = reactorMainClassNames();
        Set<String> actual = importedClasses()
                .map(JavaClass::getName)
                .collect(Collectors.toCollection(TreeSet::new));
        assertThat(actual)
                .as("every compiled main class must be imported by ArchUnit (run mvn clean verify)")
                .containsExactlyInAnyOrderElementsOf(expected);
    }

    @Test
    void kernelDependsOnlyOnTheJdkAndKernel() {
        classes().that().resideInAPackage(BASE + ".kernel..")
                .should().onlyDependOnClassesThat().resideInAnyPackage("java..", BASE + ".kernel..")
                .check(imported);
    }

    @Test
    void domainDependsOnlyOnTheJdkKernelAndDomain() {
        classes().that().resideInAPackage(BASE + ".domain..")
                .should().onlyDependOnClassesThat()
                .resideInAnyPackage("java..", BASE + ".kernel..", BASE + ".domain..")
                .check(imported);
    }

    @Test
    void domainDoesNotUseInfrastructureJdkApis() {
        noClasses().that().resideInAPackage(BASE + ".domain..")
                .should().dependOnClassesThat().resideInAnyPackage(
                        "java.sql..", "javax.sql..", "java.net..", "javax.net..",
                        "java.nio.file..", "java.nio.channels..", "java.lang.management..",
                        "java.lang.instrument..", "java.rmi..", "java.security..",
                        "javax.security..", "java.util.logging..", "java.util.prefs..")
                .check(imported);
    }

    @Test
    void appDependsOnlyOnTheJdkKernelDomainAndApplicationSpringApis() {
        classes().that().resideInAPackage(BASE + ".app..")
                .should().onlyDependOnClassesThat().resideInAnyPackage(
                        "java..", BASE + ".kernel..", BASE + ".domain..", BASE + ".app..",
                        "org.springframework.context..", "org.springframework.stereotype..",
                        "org.springframework.transaction.annotation..")
                .check(imported);
    }

    @Test
    void adapterDependsOnlyOnTheJdkKernelApplicationAdapterAndSpringWeb() {
        classes().that().resideInAPackage(BASE + ".adapter..")
                .should().onlyDependOnClassesThat().resideInAnyPackage(
                        "java..", BASE + ".kernel..", BASE + ".app..", BASE + ".adapter..",
                        "org.springframework.stereotype..", "org.springframework.web..",
                        "org.springframework.http..")
                .check(imported);
    }

    @Test
    void infrastructureCoreDependsOnlyOnTheJdkAndDomainAndMyBatis() {
        classes().that(IS_CORE_INFRASTRUCTURE)
                .should().onlyDependOnClassesThat().resideInAnyPackage(
                        "java..", BASE + ".kernel..", BASE + ".domain..", BASE + ".app..",
                        BASE + ".infrastructure..", "org.springframework.stereotype..",
                        "org.apache.ibatis..", "org.mybatis..")
                .check(imported);
    }

    @Test
    void configClassesDependOnlyOnTheJdkKernelApplicationAndSpringConfiguration() {
        // 逐类断言而不是 ArchUnit 规则：模板可以暂时没有任何 config 类，规则仍必须随时能失败。
        List<String> allowed = List.of(
                "java.", "javax.", "jdk.", BASE + ".kernel.", BASE + ".app.", BASE + ".infrastructure.config.",
                "org.springframework.stereotype.", "org.springframework.beans.factory.annotation.",
                "org.springframework.context.annotation.");
        List<String> violations = new ArrayList<>();
        for (JavaClass type : importedClasses().filter(candidate -> locate(candidate).role() == Role.CONFIG).toList()) {
            for (Dependency dependency : type.getDirectDependenciesFromSelf()) {
                String target = dependency.getTargetClass().getName();
                if (allowed.stream().noneMatch(target::startsWith)) {
                    violations.add(type.getName() + " -> " + target);
                }
            }
        }
        assertThat(violations).as("infrastructure.config may only depend on JDK, kernel, app and Spring config/@Value")
                .isEmpty();
    }

    @Test
    void integrationAdaptersDependOnlyOnApplicationAndAllowlistedSdks() {
        classes().that(IS_INTEGRATION)
                .should().onlyDependOnClassesThat().resideInAnyPackage(
                        integrationAllowedPackages())
                .check(imported);
    }

    @Test
    void bootstrapClassDependsOnlyOnTheJdkSpringBootAndCompositionRoot() {
        classes().that().resideInAPackage(BASE)
                .should().onlyDependOnClassesThat().resideInAnyPackage(
                        "java..", "org.springframework.boot..", "org.springframework.beans..", BASE + ".kernel..",
                        BASE + ".adapter..", BASE + ".infrastructure..", BASE + ".start..")
                .check(imported);
    }

    @Test
    void applicationAndAdapterNeverDependOnInfrastructure() {
        noClasses().that().resideInAnyPackage(BASE + ".app..", BASE + ".adapter..")
                .should().dependOnClassesThat().resideInAPackage(BASE + ".infrastructure..")
                .check(imported);
    }

    @Test
    void dependenciesFollowTheLayerAndContextPolicy() {
        classes().that(IN_SCOPE).should(new ArchCondition<>("follow the layer and context dependency policy") {
            @Override
            public void check(JavaClass source, ConditionEvents events) {
                RoleLocation from = locate(source);
                for (Dependency dependency : source.getDirectDependenciesFromSelf()) {
                    JavaClass target = dependency.getTargetClass();
                    if (!isInsideRoot(target)) {
                        continue;
                    }
                    RoleLocation to = locate(target);
                    if (!isAllowed(from, to)) {
                        events.add(SimpleConditionEvent.violated(dependency,
                                source.getName() + " [" + from + "] must not depend on "
                                        + target.getName() + " [" + to + "]"));
                    }
                }
            }
        }).check(imported);
    }

    @Test
    void everyApplicationContextHasADomainCounterpart() {
        Set<String> domainContexts = importedClasses()
                .filter(type -> locate(type).role() == Role.DOMAIN || locate(type).role() == Role.EVENT)
                .map(type -> locate(type).context())
                .collect(Collectors.toCollection(TreeSet::new));
        List<String> orphans = importedClasses()
                .filter(type -> locate(type).role() == Role.APP)
                .map(type -> locate(type).context())
                .filter(context -> !domainContexts.contains(context))
                .distinct()
                .sorted()
                .toList();
        assertThat(orphans)
                .as("app.<context> needs a domain.<context> package; cross-context orchestration belongs in app.workflow.<name>")
                .isEmpty();
    }

    @Test
    void allMainClassesUseDeclaredLayerAndContextPackages() {
        List<String> unknown = importedClasses()
                .filter(type -> locate(type).role() == Role.UNKNOWN)
                .map(JavaClass::getName)
                .toList();
        assertThat(unknown).as("classes outside the documented roles").isEmpty();
    }

    @Test
    void rootPackageHasExactlyOneSpringBootEntryPoint() {
        List<JavaClass> roots = importedClasses()
                .filter(type -> type.getPackageName().equals(BASE))
                .toList();
        assertThat(roots).as("the root package holds exactly the Spring Boot entry point").hasSize(1);
        assertThat(roots.get(0).isAnnotatedWith(SpringBootApplication.class)).isTrue();
    }

    @Test
    void publishedEventContractsAreImmutablePublicRecords() {
        classes().that(IN_SCOPE).should(new ArchCondition<>("publish events as public immutable records") {
            @Override
            public void check(JavaClass type, ConditionEvents events) {
                if (locate(type).role() != Role.EVENT) {
                    return;
                }
                if (!type.isRecord() || !type.getModifiers().contains(JavaModifier.PUBLIC)) {
                    events.add(SimpleConditionEvent.violated(type,
                            type.getName() + " must be a public record"));
                }
            }
        }).check(imported);
    }

    @Test
    void integrationAdaptersImplementAnApplicationPort() {
        classes().that(IN_SCOPE).should(new ArchCondition<>("implement an application port") {
            @Override
            public void check(JavaClass type, ConditionEvents events) {
                if (locate(type).role() != Role.INTEGRATION
                        || !type.getModifiers().contains(JavaModifier.PUBLIC)) {
                    return;
                }
                boolean implementsAppPort = type.getAllRawInterfaces().stream()
                        .anyMatch(api -> locate(api).role() == Role.APP
                                || locate(api).role() == Role.WORKFLOW);
                if (!implementsAppPort) {
                    events.add(SimpleConditionEvent.violated(type,
                            type.getName() + " must implement an interface declared in app.<context>"));
                }
            }
        }).check(imported);
    }

    @Test
    void transactionsLiveOnlyOnPublicAppServiceMethodsThatNeedOne() {
        noClasses().should().beAnnotatedWith(Transactional.class).check(imported);
        classes().that(IN_SCOPE).should(new ArchCondition<>("use @Transactional only on public AppService methods") {
            @Override
            public void check(JavaClass type, ConditionEvents events) {
                boolean applicationLayer = locate(type).role() == Role.APP
                        || locate(type).role() == Role.WORKFLOW;
                boolean appService = applicationLayer && type.getSimpleName().endsWith("AppService");
                for (JavaMethod method : type.getMethods()) {
                    boolean annotated = method.isAnnotatedWith(Transactional.class);
                    boolean publicInstance = method.getModifiers().contains(JavaModifier.PUBLIC)
                            && !method.getModifiers().contains(JavaModifier.STATIC);
                    if (annotated && (!applicationLayer || !appService || !publicInstance)) {
                        events.add(SimpleConditionEvent.violated(method,
                                type.getName() + "." + method.getName()
                                        + " must be a public instance method of an app.<context>.*AppService"));
                    }
                    if (!annotated && appService && publicInstance) {
                        events.add(SimpleConditionEvent.violated(method,
                                type.getName() + "." + method.getName()
                                        + " is a public AppService use case and needs @Transactional"));
                    }
                }
            }
        }).check(imported);
    }

    @Test
    void modulesHaveNoCycles() {
        slices().matching(BASE + ".(*)..")
                .should().beFreeOfCycles()
                .check(imported);
    }

    @Test
    void contextGraphsHaveNoCycles() {
        slices().matching(BASE + ".domain.(*)..").should().beFreeOfCycles().check(imported);
        slices().matching(BASE + ".app.(*)..").should().beFreeOfCycles().check(imported);
        slices().matching(BASE + ".infrastructure.(*)..").should().beFreeOfCycles().check(imported);
    }

    private static final DescribedPredicate<JavaClass> IN_SCOPE =
            new DescribedPredicate<>("class in the project root package") {
                @Override
                public boolean test(JavaClass type) {
                    return isInsideRoot(type);
                }
            };

    private static final DescribedPredicate<JavaClass> IS_CORE_INFRASTRUCTURE =
            new DescribedPredicate<>("core infrastructure class") {
                @Override
                public boolean test(JavaClass type) {
                    return locate(type).role() == Role.INFRASTRUCTURE;
                }
            };

    private static final DescribedPredicate<JavaClass> IS_INTEGRATION =
            new DescribedPredicate<>("integration adapter class") {
                @Override
                public boolean test(JavaClass type) {
                    return locate(type).role() == Role.INTEGRATION;
                }
            };

    private static final DescribedPredicate<JavaClass> IS_CONFIG =
            new DescribedPredicate<>("configuration adapter class") {
                @Override
                public boolean test(JavaClass type) {
                    return locate(type).role() == Role.CONFIG;
                }
            };

    private enum Role {
        KERNEL, DOMAIN, EVENT, APP, WORKFLOW, INFRASTRUCTURE, INTEGRATION, CONFIG, ADAPTER, START, UNKNOWN
    }

    private record RoleLocation(Role role, String context) {

        @Override
        public String toString() {
            return context.isEmpty() ? role.name().toLowerCase() : role.name().toLowerCase() + ":" + context;
        }
    }

    private static Stream<JavaClass> importedClasses() {
        return StreamSupport.stream(imported.spliterator(), false);
    }

    private static boolean isInsideRoot(JavaClass type) {
        String pkg = type.getPackageName();
        return pkg.equals(BASE) || pkg.startsWith(BASE + ".");
    }

    private static RoleLocation locate(JavaClass type) {
        return locate(type.getPackageName());
    }

    private static RoleLocation locate(String pkg) {
        if (!pkg.equals(BASE) && !pkg.startsWith(BASE + ".")) {
            return new RoleLocation(Role.UNKNOWN, "");
        }
        String relative = pkg.equals(BASE) ? "" : pkg.substring(BASE.length() + 1);
        if (relative.isEmpty()) {
            return new RoleLocation(Role.START, "");
        }
        String[] parts = relative.split("\\.");
        return switch (parts[0]) {
            case "kernel" -> new RoleLocation(Role.KERNEL, "");
            case "domain" -> {
                if (parts.length < 2) {
                    yield new RoleLocation(Role.UNKNOWN, "");
                }
                Role role = parts.length >= 3 && parts[2].equals("event") ? Role.EVENT : Role.DOMAIN;
                yield new RoleLocation(role, parts[1]);
            }
            case "app" -> {
                if (parts.length < 2) {
                    yield new RoleLocation(Role.UNKNOWN, "");
                }
                yield parts[1].equals("workflow")
                        ? new RoleLocation(Role.WORKFLOW, "")
                        : new RoleLocation(Role.APP, parts[1]);
            }
            case "infrastructure" -> {
                if (parts.length < 2) {
                    yield new RoleLocation(Role.UNKNOWN, "");
                }
                if (parts[1].equals("integration")) {
                    yield new RoleLocation(Role.INTEGRATION, parts.length >= 3 ? parts[2] : "");
                }
                if (parts[1].equals("config")) {
                    yield new RoleLocation(Role.CONFIG, "");
                }
                yield new RoleLocation(Role.INFRASTRUCTURE, parts[1]);
            }
            case "adapter" -> new RoleLocation(Role.ADAPTER, "");
            case "start" -> new RoleLocation(Role.START, "");
            default -> new RoleLocation(Role.UNKNOWN, "");
        };
    }

    private static boolean isAllowed(RoleLocation source, RoleLocation target) {
        if (source.role() == Role.UNKNOWN || target.role() == Role.UNKNOWN) {
            return false;
        }
        boolean sameContext = source.context().equals(target.context());
        return switch (source.role()) {
            case KERNEL -> target.role() == Role.KERNEL;
            case DOMAIN -> target.role() == Role.KERNEL
                    || ((target.role() == Role.DOMAIN || target.role() == Role.EVENT) && sameContext);
            case EVENT -> target.role() == Role.KERNEL
                    || (target.role() == Role.EVENT && sameContext);
            case APP -> target.role() == Role.KERNEL
                    || (target.role() == Role.APP && sameContext)
                    || (target.role() == Role.DOMAIN && sameContext)
                    || target.role() == Role.EVENT;
            case WORKFLOW -> target.role() == Role.KERNEL
                    || target.role() == Role.APP
                    || target.role() == Role.WORKFLOW
                    || target.role() == Role.EVENT;
            case INFRASTRUCTURE -> target.role() == Role.KERNEL
                    || ((target.role() == Role.INFRASTRUCTURE
                            || target.role() == Role.DOMAIN
                            || target.role() == Role.APP) && sameContext);
            case INTEGRATION -> target.role() == Role.KERNEL
                    || target.role() == Role.APP
                    || target.role() == Role.WORKFLOW
                    || (target.role() == Role.INTEGRATION && sameContext);
            case CONFIG -> target.role() == Role.KERNEL
                    || target.role() == Role.APP
                    || target.role() == Role.WORKFLOW
                    || target.role() == Role.CONFIG;
            case ADAPTER -> target.role() == Role.KERNEL
                    || target.role() == Role.APP
                    || target.role() == Role.WORKFLOW
                    || target.role() == Role.ADAPTER;
            case START -> target.role() == Role.KERNEL
                    || target.role() == Role.ADAPTER
                    || target.role() == Role.INFRASTRUCTURE
                    || target.role() == Role.START;
            case UNKNOWN -> false;
        };
    }

    private static String[] integrationAllowedPackages() {
        // @Value lets an integration adapter bind its own configuration without leaking SDK types.
        List<String> allowed = new ArrayList<>(List.of(
                "java..", BASE + ".kernel..", BASE + ".app..",
                BASE + ".infrastructure.integration..", "org.springframework.stereotype..",
                "org.springframework.beans.factory.annotation.."));
        allowed.addAll(integrationSdkPackages);
        return allowed.toArray(String[]::new);
    }

    private static List<String> loadIntegrationSdkPackages() throws Exception {
        InputStream input = ArchitectureTest.class.getResourceAsStream(
                "/architecture/integration-sdk-allowlist.txt");
        assertThat(input).as("integration SDK allowlist resource").isNotNull();
        try (BufferedReader reader = new BufferedReader(new InputStreamReader(input, StandardCharsets.UTF_8))) {
            return reader.lines().map(String::trim)
                    .filter(line -> !line.isEmpty() && !line.startsWith("#"))
                    .toList();
        }
    }

    private static List<Path> reactorClassDirectories() throws Exception {
        Path testClasses = Path.of(ArchitectureTest.class.getProtectionDomain()
                .getCodeSource().getLocation().toURI());
        Path reactorRoot = testClasses.getParent().getParent().getParent();
        assertThat(reactorRoot.resolve("pom.xml"))
                .as("reactor root found from %s", testClasses).isRegularFile();

        DocumentBuilderFactory factory = DocumentBuilderFactory.newInstance();
        factory.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true);
        Document pom = factory.newDocumentBuilder().parse(reactorRoot.resolve("pom.xml").toFile());
        NodeList moduleNodes = pom.getElementsByTagName("module");
        assertThat(moduleNodes.getLength()).as("reactor modules declared in pom.xml").isPositive();
        List<Path> directories = new ArrayList<>();
        for (int i = 0; i < moduleNodes.getLength(); i++) {
            String module = moduleNodes.item(i).getTextContent().trim();
            Path classesDir = reactorRoot.resolve(module).resolve("target/classes");
            assertThat(classesDir).as("compiled classes of module %s", module).isDirectory();
            directories.add(classesDir);
        }
        return directories;
    }

    private static Set<String> reactorMainClassNames() throws Exception {
        Set<String> classNames = new TreeSet<>();
        for (Path classesDir : reactorClassDirectories()) {
            int before = classNames.size();
            try (Stream<Path> files = Files.walk(classesDir)) {
                files.filter(path -> path.toString().endsWith(".class")).forEach(path -> {
                    String relative = classesDir.relativize(path).toString()
                            .replace(File.separatorChar, '.');
                    String name = relative.substring(0, relative.length() - ".class".length());
                    if (!name.endsWith("package-info") && !name.equals("module-info")) {
                        classNames.add(name);
                    }
                });
            }
            assertThat(classNames.size()).as("module %s has main classes", classesDir)
                    .isGreaterThan(before);
        }
        return classNames;
    }
}
