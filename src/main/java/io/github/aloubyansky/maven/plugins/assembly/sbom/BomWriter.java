package io.github.aloubyansky.maven.plugins.assembly.sbom;

import org.cyclonedx.Version;
import org.cyclonedx.exception.GeneratorException;
import org.cyclonedx.generators.BomGeneratorFactory;
import org.cyclonedx.generators.json.BomJsonGenerator;
import org.cyclonedx.generators.xml.BomXmlGenerator;
import org.cyclonedx.model.Bom;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

/**
 * Serializes CycloneDX BOM objects to JSON or XML files.
 */
public final class BomWriter {

    private BomWriter() {
    }

    /**
     * Writes a CycloneDX BOM to a file in JSON format.
     *
     * @param bom the BOM to serialize
     * @param output the output file path
     * @throws IOException if the file cannot be written
     * @throws GeneratorException if BOM generation fails
     */
    public static void writeJson(Bom bom, Path output) throws IOException, GeneratorException {
        BomJsonGenerator generator = BomGeneratorFactory.createJson(Version.VERSION_16, bom);
        Files.writeString(output, generator.toJsonString(), StandardCharsets.UTF_8);
    }

    /**
     * Writes a CycloneDX BOM to a file in XML format.
     *
     * @param bom the BOM to serialize
     * @param output the output file path
     * @throws IOException if the file cannot be written
     * @throws GeneratorException if BOM generation fails
     */
    public static void writeXml(Bom bom, Path output) throws IOException, GeneratorException {
        BomXmlGenerator generator = BomGeneratorFactory.createXml(Version.VERSION_16, bom);
        Files.writeString(output, generator.toXmlString(), StandardCharsets.UTF_8);
    }
}
