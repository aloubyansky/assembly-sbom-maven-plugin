package io.github.aloubyansky.maven.plugins.assembly.sbom;

import org.apache.maven.plugins.assembly.model.Assembly;
import org.apache.maven.plugins.assembly.model.Component;
import org.apache.maven.plugins.assembly.model.ContainerDescriptorHandlerConfig;
import org.apache.maven.plugins.assembly.model.DependencySet;
import org.apache.maven.plugins.assembly.model.FileItem;
import org.apache.maven.plugins.assembly.model.FileSet;
import org.apache.maven.plugins.assembly.model.ModuleSet;
import org.apache.maven.plugins.assembly.model.io.xpp3.AssemblyXpp3Reader;
import org.apache.maven.plugins.assembly.model.io.xpp3.ComponentXpp3Reader;
import org.codehaus.plexus.util.xml.Xpp3Dom;

import java.io.File;
import java.io.FileReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

/**
 * Resolves and parses assembly descriptors from multiple sources:
 * descriptor files, classpath references, source directories, and
 * component descriptors.
 */
public final class AssemblyDescriptorResolver {

    private static final String ASSEMBLIES_CLASSPATH_PREFIX = "/assemblies/";

    private AssemblyDescriptorResolver() {
    }

    /**
     * Parses an assembly descriptor from an input stream.
     *
     * @param inputStream the XML input stream
     * @return the parsed Assembly model
     * @throws Exception if parsing fails
     */
    public static Assembly parseDescriptor(InputStream inputStream) throws Exception {
        try (Reader reader = new InputStreamReader(inputStream, StandardCharsets.UTF_8)) {
            return new AssemblyXpp3Reader().read(reader);
        }
    }

    /**
     * Parses an assembly descriptor from a file.
     *
     * @param file the XML descriptor file
     * @return the parsed Assembly model
     * @throws Exception if parsing fails
     */
    public static Assembly parseDescriptor(File file) throws Exception {
        try (Reader reader = new FileReader(file, StandardCharsets.UTF_8)) {
            return new AssemblyXpp3Reader().read(reader);
        }
    }

    /**
     * Resolves a built-in assembly descriptor reference (e.g., "bin", "src")
     * from the assembly plugin's classpath resources.
     *
     * @param ref the descriptor reference name
     * @return the parsed Assembly, or null if the reference is not found
     * @throws Exception if parsing fails
     */
    public static Assembly resolveDescriptorRef(String ref) throws Exception {
        InputStream is = AssemblyDescriptorResolver.class.getResourceAsStream(
                ASSEMBLIES_CLASSPATH_PREFIX + ref + ".xml");
        if (is == null) {
            return null;
        }
        return parseDescriptor(is);
    }

    /**
     * Merges component descriptors referenced by the assembly into the assembly model.
     * Component descriptors add dependencySets, fileSets, files, moduleSets, and
     * containerDescriptorHandlers to the assembly.
     *
     * @param assembly the assembly to merge component descriptors into
     * @param assemblyDir the directory containing the assembly descriptor (used to resolve
     *                    relative component descriptor paths)
     * @throws Exception if parsing fails
     */
    public static void mergeComponentDescriptors(Assembly assembly, File assemblyDir)
            throws Exception {
        List<String> componentPaths = assembly.getComponentDescriptors();
        if (componentPaths == null || componentPaths.isEmpty()) {
            return;
        }

        for (String componentPath : componentPaths) {
            File componentFile = resolveComponentFile(componentPath, assemblyDir);
            if (componentFile == null || !componentFile.isFile()) {
                continue;
            }
            Component component = parseComponent(componentFile);
            mergeComponentIntoAssembly(component, assembly);
        }
    }

    /**
     * Resolves all assembly descriptors from the maven-assembly-plugin's configuration
     * in the POM, including merging any referenced component descriptors.
     *
     * @param configuration the Xpp3Dom configuration from the assembly plugin
     * @param basedir the project base directory
     * @return list of fully-merged Assembly objects
     * @throws Exception if resolution or parsing fails
     */
    public static List<Assembly> resolveFromPluginConfig(Xpp3Dom configuration, File basedir)
            throws Exception {
        List<Assembly> assemblies = new ArrayList<>();
        if (configuration == null) {
            return assemblies;
        }

        List<File> descriptorDirs = new ArrayList<>();

        resolveDescriptorFiles(configuration, basedir, assemblies, descriptorDirs);
        resolveDescriptorRefs(configuration, assemblies, descriptorDirs);
        resolveDescriptorSourceDirectory(configuration, basedir, assemblies, descriptorDirs);

        for (int i = 0; i < assemblies.size(); i++) {
            File assemblyDir = i < descriptorDirs.size() ? descriptorDirs.get(i) : basedir;
            mergeComponentDescriptors(assemblies.get(i), assemblyDir);
        }

        return assemblies;
    }

    private static void resolveDescriptorFiles(Xpp3Dom configuration, File basedir,
                                               List<Assembly> assemblies,
                                               List<File> descriptorDirs) throws Exception {
        Xpp3Dom descriptorsNode = configuration.getChild("descriptors");
        if (descriptorsNode == null) {
            return;
        }
        for (Xpp3Dom child : descriptorsNode.getChildren("descriptor")) {
            String path = child.getValue();
            if (path == null || path.isEmpty()) {
                continue;
            }
            File descriptorFile = new File(path);
            if (!descriptorFile.isAbsolute()) {
                descriptorFile = new File(basedir, path);
            }
            if (descriptorFile.isFile()) {
                assemblies.add(parseDescriptor(descriptorFile));
                descriptorDirs.add(descriptorFile.getParentFile());
            }
        }
    }

    private static void resolveDescriptorRefs(Xpp3Dom configuration,
                                              List<Assembly> assemblies,
                                              List<File> descriptorDirs) throws Exception {
        Xpp3Dom descriptorRefsNode = configuration.getChild("descriptorRefs");
        if (descriptorRefsNode == null) {
            return;
        }
        for (Xpp3Dom child : descriptorRefsNode.getChildren("descriptorRef")) {
            String ref = child.getValue();
            if (ref == null || ref.isEmpty()) {
                continue;
            }
            Assembly assembly = resolveDescriptorRef(ref);
            if (assembly != null) {
                assemblies.add(assembly);
                descriptorDirs.add(null);
            }
        }
    }

    private static void resolveDescriptorSourceDirectory(Xpp3Dom configuration, File basedir,
                                                         List<Assembly> assemblies,
                                                         List<File> descriptorDirs) throws Exception {
        Xpp3Dom descriptorSourceDirNode = configuration.getChild("descriptorSourceDirectory");
        if (descriptorSourceDirNode == null) {
            return;
        }
        String dirPath = descriptorSourceDirNode.getValue();
        if (dirPath == null || dirPath.isEmpty()) {
            return;
        }
        File dir = new File(dirPath);
        if (!dir.isAbsolute()) {
            dir = new File(basedir, dirPath);
        }
        if (!dir.isDirectory()) {
            return;
        }
        File[] xmlFiles = dir.listFiles((d, name) -> name.endsWith(".xml"));
        if (xmlFiles != null) {
            for (File xmlFile : xmlFiles) {
                assemblies.add(parseDescriptor(xmlFile));
                descriptorDirs.add(xmlFile.getParentFile());
            }
        }
    }

    private static File resolveComponentFile(String componentPath, File assemblyDir) {
        File file = new File(componentPath);
        if (file.isAbsolute()) {
            return file;
        }
        File relative = new File(assemblyDir, componentPath);
        if (relative.isFile()) {
            return relative;
        }
        return null;
    }

    private static Component parseComponent(File file) throws Exception {
        try (Reader reader = new FileReader(file, StandardCharsets.UTF_8)) {
            return new ComponentXpp3Reader().read(reader);
        }
    }

    private static void mergeComponentIntoAssembly(Component component, Assembly assembly) {
        for (DependencySet ds : component.getDependencySets()) {
            assembly.addDependencySet(ds);
        }
        for (FileSet fs : component.getFileSets()) {
            assembly.addFileSet(fs);
        }
        for (FileItem fi : component.getFiles()) {
            assembly.addFile(fi);
        }
        for (ModuleSet ms : component.getModuleSets()) {
            assembly.addModuleSet(ms);
        }
        for (ContainerDescriptorHandlerConfig ch : component.getContainerDescriptorHandlers()) {
            assembly.addContainerDescriptorHandler(ch);
        }
    }
}
