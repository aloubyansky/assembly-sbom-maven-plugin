package io.github.aloubyansky.maven.plugins.assembly.sbom;

import org.apache.maven.artifact.Artifact;
import org.apache.maven.execution.MavenSession;
import org.apache.maven.plugin.AbstractMojo;
import org.apache.maven.plugin.MojoExecutionException;
import org.apache.maven.plugin.MojoFailureException;
import org.apache.maven.plugins.annotations.Component;
import org.apache.maven.plugins.annotations.LifecyclePhase;
import org.apache.maven.plugins.annotations.Mojo;
import org.apache.maven.plugins.annotations.Parameter;
import org.apache.maven.plugins.annotations.ResolutionScope;
import org.apache.maven.plugins.assembly.model.Assembly;
import org.apache.maven.plugins.assembly.model.FileItem;
import org.apache.maven.plugins.assembly.model.FileSet;
import org.apache.maven.model.Plugin;
import org.apache.maven.project.MavenProject;
import org.apache.maven.project.ProjectBuildingRequest;
import org.apache.maven.shared.dependency.graph.DependencyGraphBuilder;
import org.codehaus.plexus.util.xml.Xpp3Dom;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Generates CycloneDX SBOMs for assemblies built by the Maven Assembly Plugin.
 * Auto-detects assembly configuration from the project's POM and produces
 * one SBOM per assembly descriptor.
 */
@Mojo(name = "sbom",
      defaultPhase = LifecyclePhase.PACKAGE,
      requiresDependencyResolution = ResolutionScope.TEST,
      threadSafe = true)
public class SbomMojo extends AbstractMojo {

    private static final String ASSEMBLY_PLUGIN_GROUP_ID = "org.apache.maven.plugins";
    private static final String ASSEMBLY_PLUGIN_ARTIFACT_ID = "maven-assembly-plugin";

    @Parameter(defaultValue = "${project}", readonly = true, required = true)
    private MavenProject project;

    @Parameter(defaultValue = "${session}", readonly = true, required = true)
    private MavenSession session;

    /** Output directory for generated SBOM files. */
    @Parameter(defaultValue = "${project.build.directory}", property = "sbom.outputDirectory")
    private File outputDirectory;

    /** CycloneDX serialization format: "json" or "xml". */
    @Parameter(defaultValue = "json", property = "sbom.format")
    private String format;

    /** Skip SBOM generation. */
    @Parameter(defaultValue = "false", property = "sbom.skip")
    private boolean skip;

    @Component
    private DependencyGraphBuilder dependencyGraphBuilder;

    @Override
    public void execute() throws MojoExecutionException, MojoFailureException {
        if (skip) {
            getLog().info("Skipping SBOM generation");
            return;
        }

        List<Assembly> assemblies = discoverAssemblies();
        if (assemblies.isEmpty()) {
            getLog().warn("No assembly descriptors found. Is the maven-assembly-plugin configured?");
            return;
        }

        for (Assembly assembly : assemblies) {
            try {
                generateSbom(assembly);
            } catch (Exception e) {
                throw new MojoExecutionException(
                        "Failed to generate SBOM for assembly '" + assembly.getId() + "'", e);
            }
        }
    }

    private List<Assembly> discoverAssemblies() throws MojoExecutionException {
        Plugin assemblyPlugin = findAssemblyPlugin();
        if (assemblyPlugin == null) {
            return List.of();
        }
        try {
            List<Assembly> assemblies = new ArrayList<>();
            resolveFromPluginLevelConfig(assemblyPlugin, assemblies);
            resolveFromExecutionConfigs(assemblyPlugin, assemblies);
            return deduplicateById(assemblies);
        } catch (Exception e) {
            throw new MojoExecutionException("Failed to resolve assembly descriptors", e);
        }
    }

    private void resolveFromPluginLevelConfig(Plugin plugin, List<Assembly> assemblies)
            throws Exception {
        Xpp3Dom config = (Xpp3Dom) plugin.getConfiguration();
        assemblies.addAll(
                AssemblyDescriptorResolver.resolveFromPluginConfig(config, project.getBasedir()));
    }

    private void resolveFromExecutionConfigs(Plugin plugin, List<Assembly> assemblies)
            throws Exception {
        for (var execution : plugin.getExecutions()) {
            Xpp3Dom config = (Xpp3Dom) execution.getConfiguration();
            if (config != null) {
                assemblies.addAll(
                        AssemblyDescriptorResolver.resolveFromPluginConfig(config, project.getBasedir()));
            }
        }
    }

    private List<Assembly> deduplicateById(List<Assembly> assemblies) {
        Map<String, Assembly> byId = new LinkedHashMap<>();
        for (Assembly assembly : assemblies) {
            byId.putIfAbsent(assembly.getId(), assembly);
        }
        return new ArrayList<>(byId.values());
    }

    private Plugin findAssemblyPlugin() {
        for (Plugin plugin : project.getBuildPlugins()) {
            if (ASSEMBLY_PLUGIN_GROUP_ID.equals(plugin.getGroupId())
                    && ASSEMBLY_PLUGIN_ARTIFACT_ID.equals(plugin.getArtifactId())) {
                return plugin;
            }
        }
        return null;
    }

    private void generateSbom(Assembly assembly) throws Exception {
        getLog().info("Generating SBOM for assembly '" + assembly.getId() + "'");

        BomBuilder bomBuilder = new BomBuilder(
                project.getGroupId(), project.getArtifactId(),
                project.getVersion(), assembly.getId());

        ArchiveInspector.ArchiveContent archiveContent = inspectArchive(assembly);

        processDependencySets(assembly, bomBuilder, archiveContent);
        processFileSets(assembly, bomBuilder, archiveContent);
        processFileItems(assembly, bomBuilder, archiveContent);

        writeBom(assembly, bomBuilder);
    }

    private ArchiveInspector.ArchiveContent inspectArchive(Assembly assembly) {
        Path archivePath = findArchive(assembly);
        if (archivePath != null) {
            getLog().info("Inspecting archive: " + archivePath);
            return ArchiveInspector.inspect(archivePath, assembly.isIncludeBaseDirectory());
        }
        getLog().warn("No archive found for assembly '" + assembly.getId()
                + "', SBOM will lack evidence/occurrence data");
        return null;
    }

    private void processDependencySets(Assembly assembly, BomBuilder bomBuilder,
                                       ArchiveInspector.ArchiveContent archiveContent)
            throws Exception {
        if (assembly.getDependencySets().isEmpty()) {
            return;
        }

        ProjectBuildingRequest buildingRequest = session.getProjectBuildingRequest();
        buildingRequest.setProject(project);

        var resolved = AssemblyDependencyResolver.resolve(
                project, buildingRequest,
                dependencyGraphBuilder, assembly.getDependencySets());

        bomBuilder.setDependencyGraph(
                AssemblyDependencyResolver.buildDependencyGraph(
                        resolved.dependencyTree(), resolved.includedArtifacts()));

        for (Artifact artifact : resolved.includedArtifacts()) {
            addArtifactComponent(artifact, bomBuilder, archiveContent);
        }
    }

    private void addArtifactComponent(Artifact artifact, BomBuilder bomBuilder,
                                      ArchiveInspector.ArchiveContent archiveContent) {
        String archivePath = null;
        String sha256 = computeArtifactHash(artifact);

        if (archiveContent != null) {
            archivePath = matchByFilename(artifact, archiveContent);
            if (archivePath == null && sha256 != null) {
                archivePath = matchByHash(sha256, archiveContent);
            }
            if (archivePath != null) {
                sha256 = archiveContent.entries().get(archivePath).sha256();
            }
        }

        bomBuilder.addMavenArtifact(
                artifact.getGroupId(), artifact.getArtifactId(),
                artifact.getVersion(), artifact.getType(),
                artifact.getClassifier(), archivePath, sha256);
    }

    private String matchByFilename(Artifact artifact,
                                   ArchiveInspector.ArchiveContent archiveContent) {
        String expectedFilename = buildExpectedFilename(artifact);
        for (String entryPath : archiveContent.entries().keySet()) {
            if (entryPath.endsWith(expectedFilename)) {
                return entryPath;
            }
        }
        return null;
    }

    private String matchByHash(String sha256,
                               ArchiveInspector.ArchiveContent archiveContent) {
        for (var entry : archiveContent.entries().entrySet()) {
            if (sha256.equals(entry.getValue().sha256())) {
                return entry.getKey();
            }
        }
        return null;
    }

    private String computeArtifactHash(Artifact artifact) {
        if (artifact.getFile() == null) {
            return null;
        }
        try {
            return ArchiveInspector.computeSha256(artifact.getFile().toPath());
        } catch (IOException e) {
            getLog().warn("Could not compute hash for " + artifact, e);
            return null;
        }
    }

    private String buildExpectedFilename(Artifact artifact) {
        return artifact.getArtifactId() + "-" + artifact.getVersion()
                + (artifact.getClassifier() != null ? "-" + artifact.getClassifier() : "")
                + "." + artifact.getType();
    }

    private void processFileSets(Assembly assembly, BomBuilder bomBuilder,
                                 ArchiveInspector.ArchiveContent archiveContent) {
        for (FileSet fileSet : assembly.getFileSets()) {
            processFileSet(fileSet, bomBuilder, archiveContent);
        }
    }

    private void processFileSet(FileSet fileSet, BomBuilder bomBuilder,
                                ArchiveInspector.ArchiveContent archiveContent) {
        File sourceDir = resolveDirectory(fileSet.getDirectory());
        if (sourceDir == null || !sourceDir.isDirectory()) {
            return;
        }

        String outputDir = normalizeOutputDir(fileSet.getOutputDirectory());

        try (DirectoryStream<Path> stream = Files.newDirectoryStream(sourceDir.toPath())) {
            for (Path file : stream) {
                if (Files.isRegularFile(file)) {
                    String archivePath = buildArchivePath(outputDir, file.getFileName().toString());
                    String sha256 = resolveHash(archivePath, file, archiveContent);
                    bomBuilder.addFile(archivePath, sha256);
                }
            }
        } catch (IOException e) {
            getLog().warn("Could not process fileSet directory " + sourceDir, e);
        }
    }

    private void processFileItems(Assembly assembly, BomBuilder bomBuilder,
                                  ArchiveInspector.ArchiveContent archiveContent) {
        for (FileItem fileItem : assembly.getFiles()) {
            processFileItem(fileItem, bomBuilder, archiveContent);
        }
    }

    private void processFileItem(FileItem fileItem, BomBuilder bomBuilder,
                                 ArchiveInspector.ArchiveContent archiveContent) {
        String source = fileItem.getSource();
        if (source == null || source.isEmpty()) {
            return;
        }

        File sourceFile = resolveFile(source);
        String destName = fileItem.getDestName();
        if (destName == null || destName.isEmpty()) {
            destName = sourceFile.getName();
        }

        String outputDir = normalizeOutputDir(fileItem.getOutputDirectory());
        String archivePath = buildArchivePath(outputDir, destName);
        String sha256 = resolveHash(archivePath, sourceFile.toPath(), archiveContent);
        bomBuilder.addFile(archivePath, sha256);
    }

    private void writeBom(Assembly assembly, BomBuilder bomBuilder) throws IOException, org.cyclonedx.exception.GeneratorException {
        outputDirectory.mkdirs();
        String finalName = project.getBuild().getFinalName();
        String extension = "json".equalsIgnoreCase(format) ? ".cdx.json" : ".cdx.xml";
        Path outputPath = outputDirectory.toPath()
                .resolve(finalName + "-" + assembly.getId() + extension);

        org.cyclonedx.model.Bom bom = bomBuilder.build();
        if ("xml".equalsIgnoreCase(format)) {
            BomWriter.writeXml(bom, outputPath);
        } else {
            BomWriter.writeJson(bom, outputPath);
        }
        getLog().info("SBOM written to " + outputPath);
    }

    private Path findArchive(Assembly assembly) {
        String baseName = project.getBuild().getFinalName() + "-" + assembly.getId();
        for (String fmt : assembly.getFormats()) {
            Path candidate = outputDirectory.toPath().resolve(baseName + "." + fmt);
            if (Files.isRegularFile(candidate)) {
                return candidate;
            }
        }
        return null;
    }

    private File resolveDirectory(String dir) {
        if (dir == null || dir.isEmpty()) {
            return null;
        }
        File file = new File(dir);
        if (!file.isAbsolute()) {
            file = new File(project.getBasedir(), dir);
        }
        return file;
    }

    private File resolveFile(String path) {
        File file = new File(path);
        if (!file.isAbsolute()) {
            file = new File(project.getBasedir(), path);
        }
        return file;
    }

    private String normalizeOutputDir(String outputDir) {
        if (outputDir == null) {
            return "";
        }
        return outputDir
                .replace("${file.separator}", "/")
                .replace("${file.separator?}", "/");
    }

    private String buildArchivePath(String outputDir, String fileName) {
        String path = outputDir.isEmpty() ? fileName : outputDir + "/" + fileName;
        return path.replaceAll("^/+", "");
    }

    private String resolveHash(String archivePath, Path sourceFile,
                               ArchiveInspector.ArchiveContent archiveContent) {
        if (archiveContent != null && archiveContent.entries().containsKey(archivePath)) {
            return archiveContent.entries().get(archivePath).sha256();
        }
        if (sourceFile != null && Files.isRegularFile(sourceFile)) {
            try {
                return ArchiveInspector.computeSha256(sourceFile);
            } catch (IOException e) {
                getLog().warn("Could not hash " + sourceFile, e);
            }
        }
        return null;
    }
}
