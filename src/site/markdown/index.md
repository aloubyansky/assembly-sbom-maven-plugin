# Assembly SBOM Maven Plugin

## Introduction

The Assembly SBOM Maven Plugin automatically generates Software Bill of Materials (SBOM) files in CycloneDX format for assemblies created by the Maven Assembly Plugin. It provides comprehensive inventory tracking for all components and files included in your distribution archives.

## What It Does

This plugin analyzes the output of the Maven Assembly Plugin and creates a detailed SBOM that documents:

- All dependencies (libraries) included in the assembly
- All files packaged in the assembly
- The complete dependency graph showing relationships between components
- Evidence of each component's presence (file paths, hashes, occurrences)
- Identity information for all packaged artifacts

## Key Features

- **Automatic Detection**: Automatically discovers and processes all assembly descriptors configured in your project
- **CycloneDX 1.6**: Generates standards-compliant SBOMs using the latest CycloneDX specification
- **Complete Inventory**: Tracks both Maven dependencies and individual files in the assembly
- **Evidence and Occurrences**: Records where each component appears in the distribution with paths relative to the distribution root, plus SHA-256 file hashes
- **Dependency Graph**: Includes the complete dependency tree showing relationships between components
- **Zero Configuration**: Works out of the box with sensible defaults - just add the plugin to your POM

## Requirements

- Java 17 or later
- Maven 3.6.3 or later
- Maven Assembly Plugin configured in your project

## Quick Start

Add the plugin to your `pom.xml`:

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

When you run `mvn package`, the plugin will automatically generate SBOM files for each assembly in your project's target directory.

For more information, see the [Usage](usage.html) and [Examples](examples.html) pages.
