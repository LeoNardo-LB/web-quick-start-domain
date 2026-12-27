def project = new File(context.projectDir, 'pom.xml').text
assert project.contains('<artifactId>demo</artifactId>')
assert project.contains('<version>1.0.0-SNAPSHOT</version>')
assert new File(context.projectDir, 'kernel/src/main/java/com/example/demo/kernel/DomainException.java').exists()
assert new File(context.projectDir, 'start/src/test/java/com/example/demo/ArchitectureTest.java').exists()
assert new File(context.projectDir, '.gitignore').exists()
assert new File(context.projectDir, 'mvnw').exists()
assert !new File(context.projectDir, 'src/main/resources/archetype-resources').exists()
