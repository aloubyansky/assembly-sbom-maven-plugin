package io.github.aloubyansky.maven.plugins.assembly.sbom;

import org.apache.maven.plugins.assembly.model.Assembly;
import org.junit.jupiter.api.Test;

import java.io.InputStream;
import java.net.URL;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class AssemblyDescriptorResolverTest {

    @Test
    void parseDescriptorFromStream() throws Exception {
        try (InputStream is = getClass().getResourceAsStream("/descriptors/test-descriptor.xml")) {
            Assembly assembly = AssemblyDescriptorResolver.parseDescriptor(is);

            assertEquals("dist", assembly.getId());
            assertEquals(List.of("zip"), assembly.getFormats());
            assertEquals(1, assembly.getDependencySets().size());
            assertEquals("/lib", assembly.getDependencySets().get(0).getOutputDirectory());
            assertEquals("runtime", assembly.getDependencySets().get(0).getScope());
            assertEquals(1, assembly.getFileSets().size());
            assertEquals("/bin", assembly.getFileSets().get(0).getOutputDirectory());
        }
    }

    @Test
    void resolveBuiltinDescriptorRef() throws Exception {
        Assembly assembly = AssemblyDescriptorResolver.resolveDescriptorRef("bin");

        assertEquals("bin", assembly.getId());
        assertFalse(assembly.getFormats().isEmpty());
    }

    @Test
    void resolveUnknownDescriptorRefReturnsNull() throws Exception {
        Assembly assembly = AssemblyDescriptorResolver.resolveDescriptorRef("nonexistent-ref-xyz");
        assertNull(assembly);
    }

    @Test
    void mergeComponentDescriptors() throws Exception {
        URL descriptorUrl = getClass().getResource("/descriptors/test-with-component.xml");
        java.io.File descriptorFile = new java.io.File(descriptorUrl.toURI());
        java.io.File descriptorDir = descriptorFile.getParentFile();

        Assembly assembly = AssemblyDescriptorResolver.parseDescriptor(descriptorFile);
        AssemblyDescriptorResolver.mergeComponentDescriptors(assembly, descriptorDir);

        assertEquals(2, assembly.getDependencySets().size());
        assertEquals("/lib", assembly.getDependencySets().get(0).getOutputDirectory());
        assertEquals("/extra-lib", assembly.getDependencySets().get(1).getOutputDirectory());

        assertEquals(1, assembly.getFileSets().size());
        assertEquals("/conf", assembly.getFileSets().get(0).getOutputDirectory());
    }
}
