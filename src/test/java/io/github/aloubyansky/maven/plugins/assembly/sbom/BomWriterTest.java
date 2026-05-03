package io.github.aloubyansky.maven.plugins.assembly.sbom;

import org.cyclonedx.model.Bom;
import org.cyclonedx.model.Component;
import org.cyclonedx.model.Metadata;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.*;

class BomWriterTest {

    @TempDir
    Path tempDir;

    @Test
    void writeJson() throws Exception {
        Bom bom = createMinimalBom();
        Path output = tempDir.resolve("test.cdx.json");

        BomWriter.writeJson(bom, output);

        assertTrue(Files.exists(output));
        String content = Files.readString(output);
        assertTrue(content.contains("\"bomFormat\" : \"CycloneDX\"")
                || content.contains("\"bomFormat\":\"CycloneDX\""));
        assertTrue(content.contains("my-app"));
    }

    @Test
    void writeXml() throws Exception {
        Bom bom = createMinimalBom();
        Path output = tempDir.resolve("test.cdx.xml");

        BomWriter.writeXml(bom, output);

        assertTrue(Files.exists(output));
        String content = Files.readString(output);
        assertTrue(content.contains("http://cyclonedx.org/schema/bom"));
        assertTrue(content.contains("my-app"));
    }

    private Bom createMinimalBom() {
        Bom bom = new Bom();
        Metadata metadata = new Metadata();
        Component main = new Component();
        main.setType(Component.Type.APPLICATION);
        main.setName("my-app");
        main.setVersion("1.0");
        metadata.setComponent(main);
        bom.setMetadata(metadata);
        return bom;
    }
}
