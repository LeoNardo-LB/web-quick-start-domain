package ${package};

import static org.assertj.core.api.Assertions.assertThat;

import com.sun.source.tree.ClassTree;
import com.sun.source.tree.CompilationUnitTree;
import com.sun.source.doctree.DocCommentTree;
import com.sun.source.tree.ExpressionStatementTree;
import com.sun.source.tree.MethodTree;
import com.sun.source.tree.ReturnTree;
import com.sun.source.tree.StatementTree;
import com.sun.source.tree.Tree;
import com.sun.source.util.DocTrees;
import com.sun.source.util.JavacTask;
import com.sun.source.util.TreePath;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import javax.lang.model.element.Modifier;
import javax.tools.Diagnostic;
import javax.tools.DiagnosticCollector;
import javax.tools.JavaCompiler;
import javax.tools.JavaFileObject;
import javax.tools.StandardJavaFileManager;
import javax.tools.ToolProvider;
import javax.xml.parsers.DocumentBuilderFactory;
import org.junit.jupiter.api.Test;
import org.w3c.dom.Document;
import org.w3c.dom.NodeList;

/**
 * Executable documentation policy: every Markdown document is reachable from AGENTS.md,
 * relative links resolve, architecture docs stay business-agnostic and business docs live
 * under docs/business, the business map covers the compiled domain/application surface,
 * and important public types and methods carry Javadoc. Presence is checked here; the
 * quality of the prose remains a review responsibility.
 */
class DocumentationTest {

    private static final String BASE = DocumentationTest.class.getPackageName();
    private static final String BUSINESS_MAP = "docs/business/business-code-map.md";
    private static final String BUSINESS_DOCS_DIR = "docs/business/";
    private static final Set<String> ARCHITECTURE_DOCS = Set.of(
            "architecture.md", "coding-guide.md", "change-playbooks.md", "interaction-patterns.md",
            "frontend-workspace.md");
    private static final Pattern MARKDOWN_LINK =
            Pattern.compile("!?\\[[^\\]]*\\]\\(([^)\\s]+)(?:\\s+\"[^\"]*\")?\\)");
    private static final Pattern FENCED_CODE = Pattern.compile("(?s)```.*?```|~~~.*?~~~");

    @Test
    void everyMarkdownDocumentIsReachableFromAgentsMd() throws Exception {
        Path root = reactorRoot();
        List<Path> documents = markdownFiles(root);
        Set<Path> reachable = new LinkedHashSet<>();
        Deque<Path> pending = new ArrayDeque<>();
        Path agents = root.resolve("AGENTS.md").normalize();
        assertThat(agents).as("AGENTS.md is the documentation root").isRegularFile();
        pending.add(agents);
        while (!pending.isEmpty()) {
            Path document = pending.removeFirst();
            if (!reachable.add(document)) {
                continue;
            }
            for (Link link : links(document)) {
                Path target = link.target();
                if (target.toString().endsWith(".md") && Files.isRegularFile(target)
                        && target.startsWith(root) && !reachable.contains(target)) {
                    pending.add(target);
                }
            }
        }
        List<String> unreachable = documents.stream()
                .filter(document -> !reachable.contains(document))
                .map(document -> root.relativize(document).toString().replace('\\', '/'))
                .toList();
        assertThat(unreachable).as("Markdown documents must be reachable from AGENTS.md").isEmpty();
    }

    @Test
    void everyDocsFileIsLinkedDirectlyFromAgentsMd() throws Exception {
        Path root = reactorRoot();
        Path agents = root.resolve("AGENTS.md");
        Set<Path> linked = links(agents).stream().map(Link::target).collect(Collectors.toSet());
        List<String> missing = markdownFiles(root).stream()
                .filter(document -> root.relativize(document).startsWith("docs"))
                .filter(document -> !linked.contains(document))
                .map(document -> root.relativize(document).toString().replace('\\', '/'))
                .toList();
        assertThat(missing).as("Every docs/*.md must be linked directly from the AGENTS.md doc map").isEmpty();
    }

    @Test
    void everyRelativeMarkdownLinkResolves() throws Exception {
        Path root = reactorRoot();
        List<String> deadLinks = new ArrayList<>();
        for (Path document : markdownFiles(root)) {
            for (Link link : links(document)) {
                if (!Files.exists(link.target())) {
                    deadLinks.add(root.relativize(document).toString().replace('\\', '/')
                            + " -> " + link.raw() + " does not exist");
                }
            }
        }
        assertThat(deadLinks).as("relative Markdown links must resolve").isEmpty();
    }

    @Test
    void businessCodeMapCoversEveryContextTypeAndEntryPoint() throws Exception {
        Path root = reactorRoot();
        String map = read(root.resolve(BUSINESS_MAP));
        List<String> missing = new ArrayList<>();
        Path packageRoot = root.resolve("domain/src/main/java").resolve(BASE.replace('.', '/'));

        Path domainRoot = packageRoot.resolve("domain");
        List<Path> domainContexts = childDirectories(domainRoot);
        assertThat(domainContexts).as("domain contexts exist").isNotEmpty();
        for (Path context : domainContexts) {
            String name = context.getFileName().toString();
            if (!map.contains(h2("上下文：" + name))) {
                missing.add("business-code-map must contain '" + h2("上下文：" + name) + "'");
            }
            try (Stream<Path> files = Files.walk(context)) {
                files.filter(path -> path.toString().endsWith(".java"))
                        .filter(path -> !path.getFileName().toString().equals("package-info.java"))
                        .map(path -> path.getFileName().toString().replace(".java", ""))
                        .filter(nameOfType -> !mentions(map, nameOfType))
                        .sorted()
                        .forEach(nameOfType -> missing.add("business-code-map does not mention domain type " + nameOfType));
            }
        }

        Path appRoot = packageRoot.resolve("app");
        if (Files.isDirectory(appRoot)) {
            try (Stream<Path> files = Files.walk(appRoot)) {
                files.filter(path -> path.getFileName().toString().endsWith("AppService.java"))
                        .map(path -> path.getFileName().toString().replace(".java", ""))
                        .filter(name -> !mentions(map, name))
                        .sorted()
                        .forEach(name -> missing.add("business-code-map does not mention AppService " + name));
            }
            Path workflowRoot = appRoot.resolve("workflow");
            for (Path workflow : childDirectories(workflowRoot)) {
                String name = workflow.getFileName().toString();
                if (!map.contains(h2("工作流：" + name))) {
                    missing.add("business-code-map must contain '" + h2("工作流：" + name) + "'");
                }
                try (Stream<Path> files = Files.walk(workflow)) {
                    files.filter(path -> path.getFileName().toString().endsWith("Workflow.java"))
                            .map(path -> path.getFileName().toString().replace(".java", ""))
                            .filter(nameOfType -> !mentions(map, nameOfType))
                            .sorted()
                            .forEach(nameOfType -> missing.add("business-code-map does not mention Workflow " + nameOfType));
                }
            }
        }
        assertThat(missing).as("business-code-map must cover the domain and application surface").isEmpty();
    }

    @Test
    void architectureAndBusinessDocumentationStaySeparated() throws Exception {
        Path root = reactorRoot();
        List<String> problems = new ArrayList<>();
        for (Path document : markdownFiles(root)) {
            String relative = root.relativize(document).toString().replace('\\', '/');
            if (!relative.startsWith("docs/")) {
                continue;
            }
            if (relative.startsWith(BUSINESS_DOCS_DIR)) {
                continue;
            }
            if (!ARCHITECTURE_DOCS.contains(relative.substring("docs/".length()))) {
                problems.add(relative + " must live under " + BUSINESS_DOCS_DIR
                        + " or be one of the top-level architecture docs " + ARCHITECTURE_DOCS);
            }
        }
        for (String name : ARCHITECTURE_DOCS) {
            Path document = root.resolve("docs").resolve(name);
            if (!Files.isRegularFile(document)) {
                problems.add("missing architecture document docs/" + name);
            }
        }
        Set<String> businessNames = businessNames(root);
        List<Path> checkedDocuments = new ArrayList<>();
        for (String name : ARCHITECTURE_DOCS) {
            checkedDocuments.add(root.resolve("docs").resolve(name));
        }
        checkedDocuments.add(root.resolve("AGENTS.md"));
        checkedDocuments.add(root.resolve("README.md"));
        for (Path document : checkedDocuments) {
            if (!Files.isRegularFile(document)) {
                continue;
            }
            String content = read(document);
            for (String name : businessNames) {
                if (mentions(content, name)) {
                    problems.add(root.relativize(document).toString().replace('\\', '/')
                            + " must stay business-agnostic but mentions '" + name + "'");
                }
            }
        }
        assertThat(problems).as("architecture docs and business docs must stay separated").isEmpty();
    }

    @Test
    void publicTypesHaveJavadoc() throws Exception {
        assertThat(javadocReport().typeProblems()).as("public types need Javadoc").isEmpty();
    }

    @Test
    void importantMethodsHaveJavadoc() throws Exception {
        assertThat(javadocReport().methodProblems()).as("important public methods need Javadoc").isEmpty();
    }

    private record JavadocReport(List<String> typeProblems, List<String> methodProblems) {
    }

    private record Link(String raw, Path target) {
    }

    private static JavadocReport javadocReport() throws Exception {
        List<String> typeProblems = new ArrayList<>();
        List<String> methodProblems = new ArrayList<>();
        JavaCompiler compiler = ToolProvider.getSystemJavaCompiler();
        assertThat(compiler).as("JDK compiler is needed to inspect Javadoc").isNotNull();
        for (Path source : mainJavaSources()) {
            try (StandardJavaFileManager files = compiler.getStandardFileManager(null, null, StandardCharsets.UTF_8)) {
                DiagnosticCollector<JavaFileObject> diagnostics = new DiagnosticCollector<>();
                Iterable<? extends JavaFileObject> units = files.getJavaFileObjects(source.toFile());
                JavacTask task = (JavacTask) compiler.getTask(
                        null, files, diagnostics, List.of("-proc:none"), null, units);
                CompilationUnitTree unit = task.parse().iterator().next();
                if (!diagnostics.getDiagnostics().isEmpty()) {
                    String messages = diagnostics.getDiagnostics().stream()
                            .map(diagnostic -> diagnostic.getKind() + ": " + diagnostic.getMessage(null))
                            .collect(Collectors.joining("; "));
                    if (diagnostics.getDiagnostics().stream()
                            .anyMatch(diagnostic -> diagnostic.getKind() == Diagnostic.Kind.ERROR)) {
                        methodProblems.add(source + " cannot be parsed: " + messages);
                        continue;
                    }
                }
                DocTrees docs = DocTrees.instance(task);
                inspectSource(source, unit, docs, typeProblems, methodProblems);
            }
        }
        return new JavadocReport(typeProblems, methodProblems);
    }

    private static void inspectSource(Path source, CompilationUnitTree unit, DocTrees docs,
            List<String> typeProblems, List<String> methodProblems) {
        String pkg = unit.getPackageName() == null ? "" : unit.getPackageName().toString();
        String relative = pkg.equals(BASE) ? "" : pkg.startsWith(BASE + ".") ? pkg.substring(BASE.length() + 1) : "";
        String[] parts = relative.isEmpty() ? new String[0] : relative.split("\\.");
        boolean domainPackage = parts.length > 0 && parts[0].equals("domain");
        boolean eventPackage = domainPackage && parts.length >= 3 && parts[2].equals("event");
        boolean appPackage = parts.length > 0 && parts[0].equals("app");
        boolean adapterPackage = parts.length > 0 && parts[0].equals("adapter");
        boolean domainOrApplication = domainPackage || appPackage;
        String sourceName = source.getFileName().toString();

        for (Tree tree : unit.getTypeDecls()) {
            if (!(tree instanceof ClassTree type)) {
                continue;
            }
            String typeName = type.getSimpleName().toString();
            boolean controller = typeName.endsWith("Controller");
            if ((domainOrApplication || (adapterPackage && controller))
                    && !hasJavadoc(docs, unit, tree)) {
                typeProblems.add(sourceName + ": type " + typeName + " needs Javadoc");
            }
            boolean interfaceType = type.getKind() == Tree.Kind.INTERFACE;
            boolean entryPoint = typeName.endsWith("AppService") || typeName.endsWith("Workflow")
                    || typeName.endsWith("EventListener") || controller;
            for (Tree member : type.getMembers()) {
                if (!(member instanceof MethodTree method) || method.getName().contentEquals("<init>")) {
                    continue;
                }
                String signature = typeName + "#" + method.getName();
                boolean required;
                String reason;
                if (domainOrApplication && interfaceType) {
                    required = !hasJavadoc(docs, unit, member);
                    reason = "interface (port) method";
                } else if ((domainOrApplication || (adapterPackage && controller))
                        && entryPoint && isPublic(method)) {
                    required = !hasJavadoc(docs, unit, member);
                    reason = "public entry-point method";
                } else if (domainPackage && !eventPackage && !interfaceType
                        && isPublic(method) && isDomainBehavior(method)) {
                    required = !hasJavadoc(docs, unit, member);
                    reason = "public domain behavior method";
                } else {
                    required = false;
                    reason = "";
                }
                if (required) {
                    methodProblems.add(sourceName + ": method " + signature + " needs Javadoc (" + reason + ")");
                }
            }
        }
    }

    private static boolean isPublic(MethodTree method) {
        return method.getModifiers().getFlags().contains(Modifier.PUBLIC);
    }

    private static boolean isDomainBehavior(MethodTree method) {
        if (method.getBody() == null || hasOverride(method)) {
            return false;
        }
        List<? extends StatementTree> statements = method.getBody().getStatements();
        if (statements.isEmpty()) {
            return false;
        }
        return !(statements.size() == 1
                && (statements.get(0) instanceof ReturnTree || statements.get(0) instanceof ExpressionStatementTree));
    }

    private static boolean hasOverride(MethodTree method) {
        return method.getModifiers().getAnnotations().stream()
                .anyMatch(annotation -> annotation.getAnnotationType().toString().endsWith("Override"));
    }

    private static boolean hasJavadoc(DocTrees docs, CompilationUnitTree unit, Tree tree) {
        DocCommentTree comment = docs.getDocCommentTree(TreePath.getPath(unit, tree));
        if (comment == null) {
            return false;
        }
        String body = comment.getFullBody().stream()
                .map(Object::toString)
                .collect(Collectors.joining())
                .trim();
        return !body.isEmpty() || !comment.getBlockTags().isEmpty();
    }

    private static List<Path> mainJavaSources() throws Exception {
        List<Path> sources = new ArrayList<>();
        for (String module : reactorModules()) {
            Path javaRoot = reactorRoot().resolve(module).resolve("src/main/java");
            if (!Files.isDirectory(javaRoot)) {
                continue;
            }
            try (Stream<Path> files = Files.walk(javaRoot)) {
                files.filter(path -> path.toString().endsWith(".java"))
                        .sorted()
                        .forEach(sources::add);
            }
        }
        assertThat(sources).as("main Java sources exist").isNotEmpty();
        return sources;
    }

    private static List<Path> markdownFiles(Path root) throws Exception {
        try (Stream<Path> files = Files.walk(root)) {
            return files.filter(Files::isRegularFile)
                    .filter(path -> path.toString().endsWith(".md"))
                    .filter(path -> !isIgnoredPath(root.relativize(path).toString().replace('\\', '/')))
                    .sorted()
                    .toList();
        }
    }

    // 按路径段跳过构建产物与依赖目录：web/node_modules 下的第三方 Markdown 不是项目文档。
    private static boolean isIgnoredPath(String relative) {
        for (String segment : relative.split("/")) {
            if (segment.equals("target") || segment.equals(".git") || segment.equals("node_modules")) {
                return true;
            }
        }
        return false;
    }

    private static List<Link> links(Path document) throws Exception {
        String markdown = FENCED_CODE.matcher(read(document)).replaceAll("");
        List<Link> links = new ArrayList<>();
        Matcher matcher = MARKDOWN_LINK.matcher(markdown);
        while (matcher.find()) {
            String raw = matcher.group(1).trim();
            if (raw.startsWith("<") && raw.endsWith(">")) {
                raw = raw.substring(1, raw.length() - 1);
            }
            String target = raw;
            int anchor = target.indexOf('#');
            if (anchor >= 0) {
                target = target.substring(0, anchor);
            }
            if (target.isBlank() || target.matches("^[a-zA-Z][a-zA-Z0-9+.-]*:.*") || target.startsWith("//")) {
                continue;
            }
            links.add(new Link(raw, document.getParent().resolve(target).normalize()));
        }
        return links;
    }

    private static String h2(String title) {
        return "#".repeat(2) + " " + title;
    }

    private static boolean mentions(String document, String typeName) {
        return Pattern.compile("(?<![A-Za-z0-9_])" + Pattern.quote(typeName) + "(?![A-Za-z0-9_])")
                .matcher(document)
                .find();
    }

    private static Set<String> businessNames(Path root) throws Exception {
        Set<String> names = new TreeSet<>();
        Path packageRoot = root.resolve("domain/src/main/java").resolve(BASE.replace('.', '/'));
        Path domainRoot = packageRoot.resolve("domain");
        for (Path context : childDirectories(domainRoot)) {
            names.add(context.getFileName().toString());
            try (Stream<Path> files = Files.walk(context)) {
                files.filter(path -> path.toString().endsWith(".java"))
                        .filter(path -> !path.getFileName().toString().equals("package-info.java"))
                        .forEach(path -> names.add(path.getFileName().toString().replace(".java", "")));
            }
        }
        Path appRoot = packageRoot.resolve("app");
        if (Files.isDirectory(appRoot)) {
            try (Stream<Path> files = Files.walk(appRoot)) {
                files.filter(path -> path.toString().endsWith(".java"))
                        .filter(path -> !path.getFileName().toString().equals("package-info.java"))
                        .forEach(path -> names.add(path.getFileName().toString().replace(".java", "")));
            }
            for (Path workflow : childDirectories(appRoot.resolve("workflow"))) {
                names.add(workflow.getFileName().toString());
            }
        }
        Path tableOwners = root.resolve("infrastructure/src/main/resources/db/table-owners.properties");
        if (Files.isRegularFile(tableOwners)) {
            for (String line : Files.readAllLines(tableOwners, StandardCharsets.UTF_8)) {
                String trimmed = line.trim();
                int separator = trimmed.indexOf('=');
                if (!trimmed.isEmpty() && !trimmed.startsWith("#") && separator > 0) {
                    names.add(trimmed.substring(0, separator).trim());
                }
            }
        }
        return names;
    }

    private static List<Path> childDirectories(Path directory) throws Exception {
        if (!Files.isDirectory(directory)) {
            return List.of();
        }
        try (Stream<Path> children = Files.list(directory)) {
            return children.filter(Files::isDirectory).sorted().toList();
        }
    }

    private static String read(Path path) throws Exception {
        return Files.readString(path, StandardCharsets.UTF_8);
    }

    private static Path reactorRoot() throws Exception {
        Path testClasses = Path.of(DocumentationTest.class.getProtectionDomain()
                .getCodeSource().getLocation().toURI());
        Path root = testClasses.getParent().getParent().getParent();
        assertThat(root.resolve("pom.xml")).as("reactor root found from %s", testClasses).isRegularFile();
        return root;
    }

    private static List<String> reactorModules() throws Exception {
        DocumentBuilderFactory factory = DocumentBuilderFactory.newInstance();
        factory.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true);
        Document pom = factory.newDocumentBuilder().parse(reactorRoot().resolve("pom.xml").toFile());
        NodeList modules = pom.getElementsByTagName("module");
        List<String> names = new ArrayList<>();
        for (int i = 0; i < modules.getLength(); i++) {
            names.add(modules.item(i).getTextContent().trim());
        }
        assertThat(names).as("reactor modules declared in pom.xml").isNotEmpty();
        return names;
    }
}
