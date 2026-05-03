package io.github.aloubyansky.maven.plugins.assembly.sbom;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Collections;
import java.util.Enumeration;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

/**
 * Inspects archive files (zip, jar, war) to catalog their entries
 * and compute cryptographic hashes for evidence tracking.
 */
public final class ArchiveInspector {

    private ArchiveInspector() {
    }

    /**
     * Information about a single entry within an archive.
     *
     * @param path the entry's path relative to the distribution root
     * @param size the uncompressed size in bytes
     * @param sha256 the SHA-256 hash of the entry's content
     */
    public record EntryInfo(String path, long size, String sha256) {
    }

    /**
     * The content catalog of an inspected archive.
     *
     * @param entries map of distribution-relative paths to their metadata
     */
    public record ArchiveContent(Map<String, EntryInfo> entries) {
        public ArchiveContent {
            entries = Collections.unmodifiableMap(entries);
        }
    }

    /**
     * Inspects a zip-based archive file and catalogs all file entries
     * with their sizes and SHA-256 hashes.
     *
     * <p>When {@code stripFirstLevel} is true, the first path segment is
     * removed from all entry paths. This corresponds to the assembly plugin's
     * {@code includeBaseDirectory=true} mode, where all entries are under a
     * single top-level directory.
     *
     * @param archivePath path to the archive file
     * @param stripFirstLevel whether to strip the first directory level from entry paths
     * @return the archive content catalog, or null if the file doesn't exist or can't be read
     */
    public static ArchiveContent inspect(Path archivePath, boolean stripFirstLevel) {
        if (!Files.isRegularFile(archivePath)) {
            return null;
        }
        try (ZipFile zipFile = new ZipFile(archivePath.toFile())) {
            Map<String, EntryInfo> entries = new LinkedHashMap<>();
            Enumeration<? extends ZipEntry> zipEntries = zipFile.entries();
            while (zipEntries.hasMoreElements()) {
                ZipEntry entry = zipEntries.nextElement();
                if (entry.isDirectory()) {
                    continue;
                }
                String path = stripFirstLevel
                        ? stripFirstPathLevel(entry.getName())
                        : entry.getName();
                if (path.isEmpty()) {
                    continue;
                }
                String hash = computeSha256(zipFile.getInputStream(entry));
                entries.put(path, new EntryInfo(path, entry.getSize(), hash));
            }
            return new ArchiveContent(entries);
        } catch (IOException e) {
            return null;
        }
    }

    /**
     * Computes the SHA-256 hash of data from an input stream.
     *
     * @param inputStream the input stream to hash
     * @return the hex-encoded SHA-256 hash
     * @throws IOException if reading fails
     */
    static String computeSha256(InputStream inputStream) throws IOException {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] buf = new byte[8192];
            int n;
            while ((n = inputStream.read(buf)) != -1) {
                digest.update(buf, 0, n);
            }
            return bytesToHex(digest.digest());
        } catch (NoSuchAlgorithmException e) {
            throw new RuntimeException(e);
        }
    }

    /**
     * Computes the SHA-256 hash of a file.
     *
     * @param file path to the file to hash
     * @return the hex-encoded SHA-256 hash
     * @throws IOException if reading fails
     */
    public static String computeSha256(Path file) throws IOException {
        try (InputStream is = Files.newInputStream(file)) {
            return computeSha256(is);
        }
    }

    /**
     * Removes the first path segment from an entry path.
     * For example, {@code "foo/bar/baz.jar"} becomes {@code "bar/baz.jar"}.
     */
    private static String stripFirstPathLevel(String path) {
        int slash = path.indexOf('/');
        if (slash < 0 || slash == path.length() - 1) {
            return "";
        }
        return path.substring(slash + 1);
    }

    private static String bytesToHex(byte[] bytes) {
        StringBuilder sb = new StringBuilder(bytes.length * 2);
        for (byte b : bytes) {
            sb.append(String.format("%02x", b));
        }
        return sb.toString();
    }
}
