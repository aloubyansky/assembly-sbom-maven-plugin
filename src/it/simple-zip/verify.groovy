import groovy.json.JsonSlurper

File sbomFile = new File(basedir, "target/simple-zip-test-1.0.0-dist.cdx.json")
assert sbomFile.exists() : "SBOM file not found: ${sbomFile}"

def sbom = new JsonSlurper().parse(sbomFile)

// Verify BOM format
assert sbom.bomFormat == "CycloneDX"

// Verify main component
assert sbom.metadata.component.type == "application"
assert sbom.metadata.component.group == "com.example.test"
assert sbom.metadata.component.name == "simple-zip-test"
assert sbom.metadata.component.version == "1.0.0"

// Verify components exist
assert sbom.components != null
assert sbom.components.size() >= 1 : "Expected at least 1 component, got ${sbom.components.size()}"

// Verify commons-io dependency is present
def commonsIo = sbom.components.find { it.name == "commons-io" }
assert commonsIo != null : "commons-io component not found"
assert commonsIo.type == "library"
assert commonsIo.group == "commons-io"
assert commonsIo.version == "2.17.0"
assert commonsIo.purl.contains("pkg:maven/commons-io/commons-io@2.17.0")

// Verify evidence/occurrence on commons-io
assert commonsIo.evidence != null : "commons-io should have evidence"
assert commonsIo.evidence.occurrences != null : "commons-io should have occurrences"
assert commonsIo.evidence.occurrences.size() > 0

// Verify dependency graph exists
assert sbom.dependencies != null
assert sbom.dependencies.size() >= 1

// Verify no orphans: all component bom-refs appear in the dependency graph
def mainRef = sbom.metadata.component.'bom-ref'
def allRefs = sbom.components.collect { it.'bom-ref' } + [mainRef]
def depRefs = sbom.dependencies.collect { it.ref }
for (ref in allRefs) {
    boolean found = depRefs.contains(ref) ||
            sbom.dependencies.any { d -> d.dependsOn?.any { it.ref == ref || it == ref } }
    assert found || depRefs.contains(ref) : "Orphan component: ${ref}"
}

println "SBOM verification passed!"
