package it.unive.jlisa.springed;

import java.io.IOException;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

public class SmokeTest {

	private static final Path ZIP = Path.of("spring-testcases/security/case-1.zip");

	@TempDir
	Path project;

	@Test
	public void smokeTest() throws IOException {
		SpringFrontendTest.unzip(ZIP, project);
		Main.main(new String[] { project.toString() });
	}
}
