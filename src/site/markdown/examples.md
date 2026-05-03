# Examples

## Binary Distribution Example

This example shows a typical binary distribution assembly with automatic SBOM generation.

### Assembly Descriptor

Create `src/assembly/bin.xml`:

```xml
<assembly xmlns="http://maven.apache.org/ASSEMBLY/2.2.0"
          xmlns:xsi="http://www.w3.org/2001/XMLSchema-instance"
          xsi:schemaLocation="http://maven.apache.org/ASSEMBLY/2.2.0 
          http://maven.apache.org/xsd/assembly-2.2.0.xsd">
    <id>bin</id>
    <formats>
        <format>tar.gz</format>
        <format>zip</format>
    </formats>
    <dependencySets>
        <dependencySet>
            <outputDirectory>lib</outputDirectory>
            <scope>runtime</scope>
        </dependencySet>
    </dependencySets>
    <fileSets>
        <fileSet>
            <directory>src/main/scripts</directory>
            <outputDirectory>bin</outputDirectory>
            <includes>
                <include>*.sh</include>
                <include>*.bat</include>
            </includes>
            <fileMode>0755</fileMode>
        </fileSet>
        <fileSet>
            <directory>${project.basedir}</directory>
            <outputDirectory>/</outputDirectory>
            <includes>
                <include>README.md</include>
                <include>LICENSE</include>
            </includes>
        </fileSet>
    </fileSets>
</assembly>
```

### POM Configuration

Add both the Assembly Plugin and Assembly SBOM Plugin to your `pom.xml`:

```xml
<build>
    <plugins>
        <plugin>
            <groupId>org.apache.maven.plugins</groupId>
            <artifactId>maven-assembly-plugin</artifactId>
            <version>3.7.1</version>
            <configuration>
                <descriptors>
                    <descriptor>src/assembly/bin.xml</descriptor>
                </descriptors>
            </configuration>
            <executions>
                <execution>
                    <id>make-assembly</id>
                    <phase>package</phase>
                    <goals>
                        <goal>single</goal>
                    </goals>
                </execution>
            </executions>
        </plugin>
        <plugin>
            <groupId>io.github.aloubyansky.maven.plugins</groupId>
            <artifactId>assembly-sbom-maven-plugin</artifactId>
            <version>1.0-SNAPSHOT</version>
            <executions>
                <execution>
                    <goals>
                        <goal>sbom</goal>
                    </goals>
                </execution>
            </executions>
        </plugin>
    </plugins>
</build>
```

When you run `mvn package`, this will generate:

- `target/myapp-1.0-bin.tar.gz` - The binary distribution archive
- `target/myapp-1.0-bin.zip` - The binary distribution archive (zip format)
- `target/myapp-1.0-bin.cdx.json` - The SBOM in JSON format

The SBOM will include:
- All runtime dependencies with occurrence paths relative to the distribution root (e.g., `lib/commons-io-2.17.0.jar`)
- All script files from `src/main/scripts` (e.g., `bin/start.sh`)
- The README.md and LICENSE files
- Complete dependency graph with no orphan components
- SHA-256 hashes for all components
- Evidence linking each component to its location in the distribution

## XML Output Format Example

To generate SBOMs in XML format instead of JSON:

```xml
<plugin>
    <groupId>io.github.aloubyansky.maven.plugins</groupId>
    <artifactId>assembly-sbom-maven-plugin</artifactId>
    <version>1.0-SNAPSHOT</version>
    <configuration>
        <format>xml</format>
    </configuration>
    <executions>
        <execution>
            <goals>
                <goal>sbom</goal>
            </goals>
        </execution>
    </executions>
</plugin>
```

This will generate `target/myapp-1.0-bin.cdx.xml` instead of the JSON format.

You can also specify the format via a system property:

```bash
mvn package -Dassembly.sbom.format=xml
```

## Skipping SBOM Generation Example

To skip SBOM generation for a specific build:

### Using Configuration

```xml
<plugin>
    <groupId>io.github.aloubyansky.maven.plugins</groupId>
    <artifactId>assembly-sbom-maven-plugin</artifactId>
    <version>1.0-SNAPSHOT</version>
    <configuration>
        <skip>true</skip>
    </configuration>
    <executions>
        <execution>
            <goals>
                <goal>sbom</goal>
            </goals>
        </execution>
    </executions>
</plugin>
```

### Using System Property

```bash
mvn package -Dassembly.sbom.skip=true
```

This is useful for:
- Development builds where SBOM generation is not needed
- CI/CD pipelines that only need SBOMs for release builds
- Troubleshooting assembly issues without SBOM overhead
