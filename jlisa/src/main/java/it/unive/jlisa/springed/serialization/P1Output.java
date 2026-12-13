package it.unive.jlisa.springed.serialization;

import com.fasterxml.jackson.core.util.DefaultIndenter;
import com.fasterxml.jackson.core.util.DefaultPrettyPrinter;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.ObjectWriter;
import it.unive.jlisa.springed.security.p1.accesspolicy.AccessPolicy;
import it.unive.jlisa.springed.webmvc.p1.registry.Registry;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.Map;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

public class P1Output {
	public static final String REGISTRY_FILE = "registry.json";
	public static final String ACCESS_POLICY_FILE = "access-policy.json";
	public static final String ERRORS_FILE = "errors.csv";

	private static final Logger LOG = LogManager.getLogger(P1Output.class);
	private static final ObjectWriter WRITER = new ObjectMapper().writer(
			new DefaultPrettyPrinter().withArrayIndenter(DefaultIndenter.SYSTEM_LINEFEED_INSTANCE));

	private final Map<String, Registry> registries = new LinkedHashMap<>();
	private final Map<String, AccessPolicy> accessPolicies = new LinkedHashMap<>();

	public void addRegistry(
			String projectName,
			Registry registry) {
		registries.put(projectName, registry);
	}

	public void addAccessPolicy(
			String projectName,
			AccessPolicy accessPolicy) {
		accessPolicies.put(projectName, accessPolicy);
	}

	public void write(
			Path outputDir)
			throws IOException {
		for (Map.Entry<String, Registry> entry : registries.entrySet()) {
			Path registryFile = outputDir.resolve(entry.getKey()).resolve(REGISTRY_FILE);
			writeJson(registryFile, entry.getValue());
			LOG.info("Wrote {} mapping(s) to {}",
					entry.getValue().getMappings().size(), registryFile.toAbsolutePath());
		}

		for (Map.Entry<String, AccessPolicy> entry : accessPolicies.entrySet()) {
			Path accessPolicyFile = outputDir.resolve(entry.getKey()).resolve(ACCESS_POLICY_FILE);
			writeJson(accessPolicyFile, entry.getValue());
			LOG.info("Wrote {} chain(s) to {}",
					entry.getValue().getChainEntries().size(), accessPolicyFile.toAbsolutePath());
		}
	}

	private static void writeJson(
			Path file,
			Object value)
			throws IOException {
		Files.createDirectories(file.getParent());
		WRITER.writeValue(file.toFile(), value);
	}
}
