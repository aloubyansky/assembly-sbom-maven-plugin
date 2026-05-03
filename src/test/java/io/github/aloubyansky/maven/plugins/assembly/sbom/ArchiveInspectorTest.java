package io.github.aloubyansky.maven.plugins.assembly.sbom;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.Map;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

import static org.junit.jupiter.api.Assertions.*;

class ArchiveInspectorTest {

    @TempDir
    Path tempDir;

    @Test
    void inspectZipArchiveNoBaseDir() throws Exception {
        Path zipPath = createTestZip(false);

        ArchiveInspector.ArchiveContent content = ArchiveInspector.inspect(zipPath, false);

        Map<String, ArchiveInspector.EntryInfo> entries = content.entries();
        assertEquals(2, entries.size());
        assertTrue(entries.containsKey("lib/commons-lang3-3.14.0.jar"));
        assertTrue(entries.containsKey("bin/start.sh"));

        ArchiveInspector.EntryInfo jarEntry = entries.get("lib/commons-lang3-3.14.0.jar");
        assertNotNull(jarEntry.sha256());
        assertTrue(jarEntry.size() > 0);
    }

    @Test
    void inspectZipArchiveWithBaseDir() throws Exception {
        Path zipPath = createTestZip(true);

        ArchiveInspector.ArchiveContent content = ArchiveInspector.inspect(zipPath, true);

        Map<String, ArchiveInspector.EntryInfo> entries = content.entries();
        assertEquals(2, entries.size());
        assertTrue(entries.containsKey("lib/commons-lang3-3.14.0.jar"));
        assertTrue(entries.containsKey("bin/start.sh"));
    }

    @Test
    void inspectNonExistentFileReturnsNull() {
        Path missing = tempDir.resolve("nonexistent.zip");
        ArchiveInspector.ArchiveContent content = ArchiveInspector.inspect(missing, false);
        assertNull(content);
    }

    private Path createTestZip(boolean includeBaseDir) throws IOException {
        Path zipPath = tempDir.resolve("test-assembly.zip");
        String prefix = includeBaseDir ? "myapp-1.0/" : "";
        try (ZipOutputStream zos = new ZipOutputStream(
                java.nio.file.Files.newOutputStream(zipPath))) {
            zos.putNextEntry(new ZipEntry(prefix + "lib/commons-lang3-3.14.0.jar"));
            zos.write("fake-jar-content".getBytes(StandardCharsets.UTF_8));
            zos.closeEntry();

            zos.putNextEntry(new ZipEntry(prefix + "bin/start.sh"));
            zos.write("#!/bin/bash\necho hello".getBytes(StandardCharsets.UTF_8));
            zos.closeEntry();
        }
        return zipPath;
    }
}
