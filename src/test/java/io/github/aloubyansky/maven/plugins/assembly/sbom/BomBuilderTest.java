package io.github.aloubyansky.maven.plugins.assembly.sbom;

import org.cyclonedx.model.Bom;
import org.cyclonedx.model.Component;
import org.cyclonedx.model.Dependency;
import org.junit.jupiter.api.Test;

import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

class BomBuilderTest {

    @Test
    void mainComponentIsApplicationType() {
        BomBuilder builder = new BomBuilder("com.example", "my-app", "1.0.0", "dist");
        Bom bom = builder.build();

        assertNotNull(bom.getMetadata());
        assertNotNull(bom.getMetadata().getComponent());
        assertEquals(Component.Type.APPLICATION, bom.getMetadata().getComponent().getType());
        assertEquals("com.example", bom.getMetadata().getComponent().getGroup());
        assertEquals("my-app", bom.getMetadata().getComponent().getName());
        assertEquals("1.0.0", bom.getMetadata().getComponent().getVersion());
    }

    @Test
    void addMavenArtifactCreatesLibraryComponent() {
        BomBuilder builder = new BomBuilder("com.example", "my-app", "1.0.0", "dist");
        builder.addMavenArtifact("org.apache.commons", "commons-lang3", "3.14.0",
                "jar", null, "lib/commons-lang3-3.14.0.jar", "abc123");

        Bom bom = builder.build();

        assertEquals(1, bom.getComponents().size());
        Component comp = bom.getComponents().get(0);
        assertEquals(Component.Type.LIBRARY, comp.getType());
        assertEquals("org.apache.commons", comp.getGroup());
        assertEquals("commons-lang3", comp.getName());
        assertEquals("3.14.0", comp.getVersion());
        assertTrue(comp.getPurl().contains("pkg:maven/org.apache.commons/commons-lang3@3.14.0"));
    }

    @Test
    void addFileCreatesFileComponent() {
        BomBuilder builder = new BomBuilder("com.example", "my-app", "1.0.0", "dist");
        builder.addFile("bin/start.sh", "def456");

        Bom bom = builder.build();

        assertEquals(1, bom.getComponents().size());
        Component comp = bom.getComponents().get(0);
        assertEquals(Component.Type.FILE, comp.getType());
        assertEquals("start.sh", comp.getName());
        assertTrue(comp.getPurl().contains("pkg:generic/start.sh"));
    }

    @Test
    void dependencyGraphHasNoOrphans() {
        BomBuilder builder = new BomBuilder("com.example", "my-app", "1.0.0", "dist");
        builder.addMavenArtifact("org.a", "artifact-a", "1.0", "jar", null,
                "lib/artifact-a-1.0.jar", "aaa");
        builder.addMavenArtifact("org.b", "artifact-b", "2.0", "jar", null,
                "lib/artifact-b-2.0.jar", "bbb");
        builder.addFile("bin/run.sh", "ccc");

        builder.setDependencyGraph(Map.of(
                "org.a:artifact-a:1.0", List.of("org.b:artifact-b:2.0"),
                "org.b:artifact-b:2.0", List.of()
        ));

        Bom bom = builder.build();

        List<Dependency> deps = bom.getDependencies();
        assertNotNull(deps);

        String mainRef = bom.getMetadata().getComponent().getBomRef();
        Dependency mainDep = deps.stream()
                .filter(d -> mainRef.equals(d.getRef()))
                .findFirst().orElse(null);
        assertNotNull(mainDep, "Main component must have a dependency entry");
        assertFalse(mainDep.getDependencies().isEmpty(),
                "Main component must depend on top-level items");

        Set<String> allRefs = new HashSet<>();
        allRefs.add(mainRef);
        for (Component c : bom.getComponents()) {
            allRefs.add(c.getBomRef());
        }
        Set<String> reachable = new HashSet<>();
        reachable.add(mainRef);
        collectReachable(mainRef, deps, reachable);
        assertEquals(allRefs, reachable, "All components must be reachable from main");
    }

    private void collectReachable(String ref, List<Dependency> allDeps, Set<String> reachable) {
        for (Dependency d : allDeps) {
            if (ref.equals(d.getRef()) && d.getDependencies() != null) {
                for (Dependency child : d.getDependencies()) {
                    if (reachable.add(child.getRef())) {
                        collectReachable(child.getRef(), allDeps, reachable);
                    }
                }
            }
        }
    }
}
