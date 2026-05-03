# Assembly SBOM Maven Plugin

A Maven plugin that generates [CycloneDX](https://cyclonedx.org/) SBOMs (Software Bill of Materials) for archives built by the [Maven Assembly Plugin](https://maven.apache.org/plugins/maven-assembly-plugin/).

## Why

The standard CycloneDX Maven plugin generates SBOMs based on the project's dependency tree. When you use the Maven Assembly Plugin to create custom distribution archives (ZIPs, tarballs, etc.), the resulting SBOM doesn't reflect what's actually **inside** the archive. This plugin bridges that gap by:

- Reading the assembly descriptor(s) configured in your project
- Resolving which dependencies, file sets, and file items end up in each assembly
- Inspecting the built archive to record SHA-256 hashes and file paths as evidence
- Producing a per-assembly CycloneDX SBOM that accurately describes the archive contents

## Requirements

- Maven 3.9.9+
- Java 17+

## Usage

Add the plugin to your `pom.xml`:

```xml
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
```

The plugin auto-detects the `maven-assembly-plugin` configuration from your POM and generates an SBOM for each assembly descriptor.

Run it as part of the build:

```shell
mvn package
```

Or invoke the goal directly:

```shell
mvn assembly-sbom:sbom
```

The SBOM is written to `target/<finalName>-<assemblyId>.cdx.json` (or `.cdx.xml`).

## Configuration

| Parameter        | Property               | Default                        | Description                                    |
|------------------|------------------------|--------------------------------|------------------------------------------------|
| `outputDirectory`| `sbom.outputDirectory` | `${project.build.directory}`   | Output directory for generated SBOM files      |
| `format`         | `sbom.format`          | `json`                         | CycloneDX format: `json` or `xml`              |
| `skip`           | `sbom.skip`            | `false`                        | Skip SBOM generation                           |

## How It Works

1. **Discover** assembly descriptors from the `maven-assembly-plugin` configuration (both plugin-level and per-execution).
2. **Resolve** dependency sets using the Maven dependency graph, applying includes/excludes and scope filters from the assembly descriptor.
3. **Inspect** the built archive (if available) to extract file entries and SHA-256 hashes.
4. **Match** resolved artifacts to archive entries by filename or hash to record occurrence evidence.
5. **Generate** a CycloneDX BOM with components, dependency graph, and file evidence.

## License

[Apache License 2.0](LICENSE)
