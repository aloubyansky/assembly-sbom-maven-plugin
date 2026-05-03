package io.github.aloubyansky.maven.plugins.assembly.sbom;

import org.cyclonedx.model.Bom;
import org.cyclonedx.model.Component;
import org.cyclonedx.model.Dependency;
import org.cyclonedx.model.Evidence;
import org.cyclonedx.model.Hash;
import org.cyclonedx.model.Metadata;
import org.cyclonedx.model.component.evidence.Identity;
import org.cyclonedx.model.component.evidence.Method;
import org.cyclonedx.model.component.evidence.Occurrence;

import java.util.ArrayList;
import java.util.Date;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Constructs a CycloneDX BOM from assembly content. Tracks Maven artifact
 * components, file components, and their dependency relationships to
 * produce a connected dependency graph with no orphan components.
 */
public class BomBuilder {

    private final String projectGroupId;
    private final String projectArtifactId;
    private final String projectVersion;
    private final String assemblyId;
    private final String mainBomRef;

    private final List<Component> components = new ArrayList<>();
    private final Map<String, String> bomRefByArtifactKey = new LinkedHashMap<>();
    private final Set<String> directChildren = new LinkedHashSet<>();
    private Map<String, List<String>> artifactDependencyGraph;

    /**
     * Creates a new BOM builder for the given project and assembly.
     *
     * @param projectGroupId the project's Maven groupId
     * @param projectArtifactId the project's Maven artifactId
     * @param projectVersion the project's version
     * @param assemblyId the assembly descriptor's id
     */
    public BomBuilder(String projectGroupId, String projectArtifactId,
                      String projectVersion, String assemblyId) {
        this.projectGroupId = projectGroupId;
        this.projectArtifactId = projectArtifactId;
        this.projectVersion = projectVersion;
        this.assemblyId = assemblyId;
        this.mainBomRef = "assembly-" + assemblyId;
    }

    /**
     * Adds a Maven artifact as a LIBRARY component with Maven PURL,
     * evidence identity, and occurrence data.
     *
     * @param groupId the artifact's groupId
     * @param artifactId the artifact's artifactId
     * @param version the artifact's version
     * @param type the artifact's type (e.g., "jar")
     * @param classifier the artifact's classifier, or null
     * @param archivePath the path within the assembly archive, or null
     * @param sha256 the SHA-256 hash of the artifact, or null
     */
    public void addMavenArtifact(String groupId, String artifactId, String version,
                                 String type, String classifier,
                                 String archivePath, String sha256) {
        Component comp = createMavenComponent(groupId, artifactId, version, type, classifier);

        if (sha256 != null) {
            comp.addHash(new Hash(Hash.Algorithm.SHA_256, sha256));
        }

        comp.setEvidence(buildMavenEvidence(archivePath));

        String artifactKey = buildArtifactKey(groupId, artifactId, version, classifier);
        bomRefByArtifactKey.put(artifactKey, comp.getBomRef());
        directChildren.add(comp.getBomRef());
        components.add(comp);
    }

    /**
     * Adds a file as a FILE component with generic PURL and occurrence data.
     *
     * @param archivePath the path within the assembly archive
     * @param sha256 the SHA-256 hash of the file, or null
     */
    public void addFile(String archivePath, String sha256) {
        Component comp = createFileComponent(archivePath, sha256);
        comp.setEvidence(buildFileEvidence(archivePath, sha256));

        directChildren.add(comp.getBomRef());
        components.add(comp);
    }

    /**
     * Sets the Maven dependency graph for artifact components.
     * Keys are artifact keys (groupId:artifactId:version[:classifier]),
     * values are lists of dependency artifact keys.
     *
     * @param graph the dependency graph map
     */
    public void setDependencyGraph(Map<String, List<String>> graph) {
        this.artifactDependencyGraph = graph;
    }

    /**
     * Builds the CycloneDX BOM with all added components and a connected
     * dependency graph where every component is reachable from the main component.
     *
     * @return the constructed CycloneDX BOM
     */
    public Bom build() {
        Bom bom = new Bom();
        bom.setSerialNumber("urn:uuid:" + UUID.randomUUID());
        bom.setMetadata(buildMetadata());
        bom.setComponents(new ArrayList<>(components));
        buildDependencies(bom);
        return bom;
    }

    private Metadata buildMetadata() {
        Metadata metadata = new Metadata();
        metadata.setTimestamp(new Date());
        metadata.setComponent(createMainComponent());
        return metadata;
    }

    private Component createMainComponent() {
        Component main = new Component();
        main.setType(Component.Type.APPLICATION);
        main.setGroup(projectGroupId);
        main.setName(projectArtifactId);
        main.setVersion(projectVersion);
        main.setBomRef(mainBomRef);
        main.setPurl("pkg:maven/" + projectGroupId + "/" + projectArtifactId
                + "@" + projectVersion);
        return main;
    }

    private Component createMavenComponent(String groupId, String artifactId,
                                           String version, String type, String classifier) {
        Component comp = new Component();
        comp.setType(Component.Type.LIBRARY);
        comp.setGroup(groupId);
        comp.setName(artifactId);
        comp.setVersion(version);
        comp.setBomRef(mavenBomRef(groupId, artifactId, version, type, classifier));
        comp.setPurl(buildMavenPurl(groupId, artifactId, version, type, classifier));
        return comp;
    }

    private Component createFileComponent(String archivePath, String sha256) {
        Component comp = new Component();
        comp.setType(Component.Type.FILE);

        String fileName = extractFileName(archivePath);
        comp.setName(fileName);

        String bomRef = "file-" + archivePath.replace("/", "-").replace("\\", "-");
        comp.setBomRef(bomRef);

        String purl = "pkg:generic/" + fileName;
        if (sha256 != null) {
            purl += "?checksum=sha256:" + sha256;
            comp.addHash(new Hash(Hash.Algorithm.SHA_256, sha256));
        }
        comp.setPurl(purl);
        return comp;
    }

    private Evidence buildMavenEvidence(String archivePath) {
        Evidence evidence = new Evidence();
        if (archivePath != null) {
            Occurrence occ = new Occurrence();
            occ.setLocation(archivePath);
            evidence.addOccurrence(occ);
        }

        Identity identity = new Identity();
        identity.setField(Identity.Field.PURL);
        identity.setConfidence(1.0);
        Method method = new Method();
        method.setTechnique(Method.Technique.MANIFEST_ANALYSIS);
        method.setValue("maven-pom-analysis");
        identity.setMethods(List.of(method));
        evidence.setIdentities(List.of(identity));

        return evidence;
    }

    private Evidence buildFileEvidence(String archivePath, String sha256) {
        Evidence evidence = new Evidence();
        Occurrence occ = new Occurrence();
        occ.setLocation(archivePath);
        evidence.addOccurrence(occ);

        if (sha256 != null) {
            Identity identity = new Identity();
            identity.setField(Identity.Field.HASH);
            identity.setConfidence(1.0);
            Method method = new Method();
            method.setTechnique(Method.Technique.HASH_COMPARISON);
            identity.setMethods(List.of(method));
            evidence.setIdentities(List.of(identity));
        }
        return evidence;
    }

    private void buildDependencies(Bom bom) {
        Set<String> transitiveChildren = collectTransitiveChildren();

        Dependency mainDep = new Dependency(mainBomRef);
        for (String childRef : directChildren) {
            if (!transitiveChildren.contains(childRef)) {
                mainDep.addDependency(new Dependency(childRef));
            }
        }
        bom.addDependency(mainDep);

        addArtifactDependencies(bom);
        addFileDependencyEntries(bom);
    }

    private Set<String> collectTransitiveChildren() {
        Set<String> transitiveChildren = new LinkedHashSet<>();
        if (artifactDependencyGraph != null) {
            for (List<String> deps : artifactDependencyGraph.values()) {
                for (String depKey : deps) {
                    String ref = bomRefByArtifactKey.get(depKey);
                    if (ref != null) {
                        transitiveChildren.add(ref);
                    }
                }
            }
        }
        return transitiveChildren;
    }

    private void addArtifactDependencies(Bom bom) {
        if (artifactDependencyGraph == null) {
            return;
        }
        for (Map.Entry<String, List<String>> entry : artifactDependencyGraph.entrySet()) {
            String ref = bomRefByArtifactKey.get(entry.getKey());
            if (ref == null) {
                continue;
            }
            Dependency dep = new Dependency(ref);
            for (String childKey : entry.getValue()) {
                String childRef = bomRefByArtifactKey.get(childKey);
                if (childRef != null) {
                    dep.addDependency(new Dependency(childRef));
                }
            }
            bom.addDependency(dep);
        }
    }

    private void addFileDependencyEntries(Bom bom) {
        for (Component comp : components) {
            if (comp.getType() == Component.Type.FILE) {
                bom.addDependency(new Dependency(comp.getBomRef()));
            }
        }
    }

    private static String extractFileName(String path) {
        return path.contains("/")
                ? path.substring(path.lastIndexOf('/') + 1)
                : path;
    }

    private static String buildMavenPurl(String groupId, String artifactId,
                                         String version, String type, String classifier) {
        String purl = "pkg:maven/" + groupId + "/" + artifactId + "@" + version
                + "?type=" + (type != null ? type : "jar");
        if (classifier != null && !classifier.isEmpty()) {
            purl += "&classifier=" + classifier;
        }
        return purl;
    }

    private static String mavenBomRef(String groupId, String artifactId, String version,
                                      String type, String classifier) {
        return buildMavenPurl(groupId, artifactId, version, type, classifier);
    }

    private static String buildArtifactKey(String groupId, String artifactId,
                                           String version, String classifier) {
        String key = groupId + ":" + artifactId + ":" + version;
        if (classifier != null && !classifier.isEmpty()) {
            key += ":" + classifier;
        }
        return key;
    }
}
