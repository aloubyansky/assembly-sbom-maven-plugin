package io.github.aloubyansky.maven.plugins.assembly.sbom;

import org.apache.maven.artifact.Artifact;
import org.apache.maven.artifact.resolver.filter.ScopeArtifactFilter;
import org.apache.maven.plugins.assembly.model.DependencySet;
import org.apache.maven.project.MavenProject;
import org.apache.maven.project.ProjectBuildingRequest;
import org.apache.maven.shared.dependency.graph.DependencyGraphBuilder;
import org.apache.maven.shared.dependency.graph.DependencyGraphBuilderException;
import org.apache.maven.shared.dependency.graph.DependencyNode;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Resolves Maven artifacts that would be included in an assembly based on
 * the assembly descriptor's dependency set configurations. Also builds
 * the dependency graph structure for CycloneDX output.
 */
public final class AssemblyDependencyResolver {

    private AssemblyDependencyResolver() {
    }

    /**
     * Result of dependency resolution containing included artifacts and the dependency tree.
     *
     * @param includedArtifacts the set of Maven artifacts that match the dependency set criteria
     * @param dependencyTree the full dependency tree of the project
     */
    public record ResolvedDependencies(
            Set<Artifact> includedArtifacts,
            DependencyNode dependencyTree
    ) {
    }

    /**
     * Resolves which Maven artifacts are included in the assembly based on
     * the given dependency sets. Applies scope filtering and include/exclude
     * pattern matching.
     *
     * @param project the Maven project
     * @param buildingRequest the project building request
     * @param graphBuilder the dependency graph builder
     * @param dependencySets the dependency sets from the assembly descriptor
     * @return resolved dependencies with included artifacts and the dependency tree
     * @throws DependencyGraphBuilderException if dependency graph building fails
     */
    public static ResolvedDependencies resolve(
            MavenProject project,
            ProjectBuildingRequest buildingRequest,
            DependencyGraphBuilder graphBuilder,
            List<DependencySet> dependencySets) throws DependencyGraphBuilderException {

        if (project == null) {
            throw new IllegalArgumentException("project cannot be null");
        }
        if (buildingRequest == null) {
            throw new IllegalArgumentException("buildingRequest cannot be null");
        }

        Set<Artifact> included = new LinkedHashSet<>();
        DependencyNode tree = graphBuilder.buildDependencyGraph(buildingRequest, null);

        for (DependencySet ds : dependencySets) {
            collectArtifactsForDependencySet(project, ds, included);
        }

        return new ResolvedDependencies(included, tree);
    }

    /**
     * Builds a dependency graph map from the dependency tree, filtered to only
     * include artifacts that are in the assembly.
     *
     * @param root the root dependency node
     * @param includedArtifacts the set of artifacts included in the assembly
     * @return map of artifact key to list of its dependency keys (only included ones)
     */
    public static Map<String, List<String>> buildDependencyGraph(
            DependencyNode root, Set<Artifact> includedArtifacts) {
        Map<String, List<String>> graph = new LinkedHashMap<>();
        Set<String> includedKeys = new LinkedHashSet<>();
        for (Artifact a : includedArtifacts) {
            includedKeys.add(artifactKey(a));
        }
        walkNode(root, includedKeys, graph);
        return graph;
    }

    /**
     * Creates a unique key for a Maven artifact.
     *
     * @param artifact the Maven artifact
     * @return a string key in the format groupId:artifactId:version[:classifier]
     */
    public static String artifactKey(Artifact artifact) {
        String key = artifact.getGroupId() + ":" + artifact.getArtifactId() + ":" + artifact.getVersion();
        if (artifact.getClassifier() != null && !artifact.getClassifier().isEmpty()) {
            key += ":" + artifact.getClassifier();
        }
        return key;
    }

    private static void collectArtifactsForDependencySet(
            MavenProject project, DependencySet ds, Set<Artifact> included) {
        String scope = ds.getScope() != null ? ds.getScope() : "runtime";
        ScopeArtifactFilter scopeFilter = new ScopeArtifactFilter(scope);

        Set<Artifact> projectArtifacts = project.getArtifacts();
        if (projectArtifacts != null) {
            for (Artifact artifact : projectArtifacts) {
                if (scopeFilter.include(artifact)
                        && matchesPatterns(artifact, ds.getIncludes(), ds.getExcludes())) {
                    included.add(artifact);
                }
            }
        }

        if (ds.isUseProjectArtifact() && project.getArtifact() != null
                && project.getArtifact().getFile() != null) {
            included.add(project.getArtifact());
        }
    }

    static boolean matchesPatterns(Artifact artifact, List<String> includes, List<String> excludes) {
        String coords = artifact.getGroupId() + ":" + artifact.getArtifactId();
        String coordsFull = coords + ":" + artifact.getType()
                + (artifact.getClassifier() != null ? ":" + artifact.getClassifier() : "");

        if (includes != null && !includes.isEmpty()) {
            if (!anyPatternMatches(coords, coordsFull, includes)) {
                return false;
            }
        }

        if (excludes != null && !excludes.isEmpty()) {
            if (anyPatternMatches(coords, coordsFull, excludes)) {
                return false;
            }
        }

        return true;
    }

    private static boolean anyPatternMatches(String coords, String coordsFull, List<String> patterns) {
        for (String pattern : patterns) {
            if (matchesPattern(coords, coordsFull, pattern)) {
                return true;
            }
        }
        return false;
    }

    private static boolean matchesPattern(String coords, String coordsFull, String pattern) {
        if (pattern.contains("*")) {
            String regex = pattern.replace(".", "\\.").replace("*", ".*");
            return coords.matches(regex) || coordsFull.matches(regex);
        }
        return coords.equals(pattern) || coordsFull.startsWith(pattern);
    }

    private static void walkNode(DependencyNode node, Set<String> includedKeys,
                                 Map<String, List<String>> graph) {
        String key = artifactKey(node.getArtifact());
        if (!includedKeys.contains(key)) {
            for (DependencyNode child : node.getChildren()) {
                walkNode(child, includedKeys, graph);
            }
            return;
        }
        List<String> children = new ArrayList<>();
        for (DependencyNode child : node.getChildren()) {
            String childKey = artifactKey(child.getArtifact());
            if (includedKeys.contains(childKey)) {
                children.add(childKey);
            }
            walkNode(child, includedKeys, graph);
        }
        graph.putIfAbsent(key, children);
    }
}
