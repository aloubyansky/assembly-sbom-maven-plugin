# Usage

## Basic Usage

To use the Assembly SBOM Maven Plugin, add it to your project's `pom.xml` in the build plugins section. The plugin is typically bound to the `package` phase:

```xml
<build>
    <plugins>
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

When you run `mvn package`, the plugin will execute after the Assembly Plugin and generate SBOM files.

## How It Works

The plugin performs the following steps:

1. **Finds Assembly Plugin Configuration**: Locates the Maven Assembly Plugin in your project's build configuration
2. **Reads Assembly Descriptors**: Parses all assembly descriptor files referenced in the Assembly Plugin configuration
3. **Resolves Artifacts**: Determines which Maven dependencies are included in each assembly based on the descriptor's dependency sets
4. **Inspects Archive**: Analyzes the generated assembly archive to identify all files and their locations
5. **Generates SBOM**: Creates a CycloneDX SBOM file documenting all components, files, evidence, and dependency relationships

## Output Files

The plugin generates one SBOM file for each assembly created by the Assembly Plugin. The output files follow this naming convention:

```
${finalName}-${assemblyId}.cdx.json
```

For example, if your project's `finalName` is `myapp-1.0` and the assembly ID is `bin`, the SBOM file will be named `myapp-1.0-bin.cdx.json`.

By default, SBOM files are written to the `target` directory alongside the assembly archives.

## Configuration Parameters

The plugin supports the following configuration parameters:

| Parameter | Type | Default | Property | Description |
|-----------|------|---------|----------|-------------|
| `outputDirectory` | File | `${project.build.directory}` | `assembly.sbom.outputDirectory` | Directory where SBOM files will be written |
| `format` | String | `json` | `assembly.sbom.format` | Output format: `json` or `xml` |
| `skip` | boolean | `false` | `assembly.sbom.skip` | Skip SBOM generation |

Example configuration:

```xml
<plugin>
    <groupId>io.github.aloubyansky.maven.plugins</groupId>
    <artifactId>assembly-sbom-maven-plugin</artifactId>
    <version>1.0-SNAPSHOT</version>
    <configuration>
        <format>xml</format>
        <outputDirectory>${project.build.directory}/sboms</outputDirectory>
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

## Running from Command Line

You can also run the plugin directly from the command line without adding it to your POM:

```bash
mvn io.github.aloubyansky.maven.plugins:assembly-sbom-maven-plugin:sbom
```

This is useful for one-off SBOM generation or testing.

## SBOM Content

The generated SBOM includes the following information:

### Components

Each component in the SBOM represents either:

- **Library**: A Maven dependency included in the assembly (type: `library`)
- **File**: An individual file packaged in the assembly (type: `file`)

All components include:
- Name and version
- Package URL (purl) for Maven artifacts
- SHA-256 file hashes

### Evidence

For each component, the SBOM records evidence of its presence in the assembly:

- **Occurrences**: The file paths where the component appears in the distribution, relative to the distribution root directory. When the assembly uses `includeBaseDirectory=true`, the base directory prefix is stripped so paths reflect the layout as seen from inside the distribution (e.g., `lib/commons-io-2.17.0.jar` rather than `myapp-1.0/lib/commons-io-2.17.0.jar`).
- **Identity**: Information confirming the component's identity — Maven POM analysis for artifacts, hash comparison for files.
- **Hashes**: SHA-256 checksums of the component files for verification.

Components are correlated with archive entries by filename matching and SHA-256 hash comparison. Hash-based matching ensures correct correlation even when artifacts use custom `outputFileNameMapping` in the assembly descriptor.

### Dependency Graph

The SBOM includes a complete dependency graph showing:

- Direct dependencies of your project
- Transitive dependencies
- Relationships between components

This graph enables analysis of the dependency tree and helps identify the origin of each component in your assembly.
