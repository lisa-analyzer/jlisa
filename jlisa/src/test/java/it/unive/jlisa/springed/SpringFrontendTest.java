package it.unive.jlisa.springed;

import static org.junit.jupiter.api.Assertions.assertEquals;

import it.unive.jlisa.springed.frontend.SpringFrontend;
import it.unive.lisa.program.Unit;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.Arrays;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

public class SpringFrontendTest {

	public enum Track {

		WEBMVC("webmvc"),
		SECURITY("security");

		private final Path cases;

		Track(
				String track) {
			this.cases = Path.of("spring-testcases", track);
		}

		public Path extract(
				String name,
				Path into)
				throws IOException {
			unzip(cases.resolve(name + ".zip"), into);
			return into.resolve(name);
		}

		public Path sourceRoot(
				String name,
				Path into)
				throws IOException {
			return extract(name, into).resolve("src/main/java");
		}
	}

	private static final String SECURITY_PACKAGE = "com.example.spring.security.";

	@TempDir
	Path cases;

	private static Stream<Arguments> units() {
		return Stream.of(
				Arguments.of(Track.WEBMVC, "case-1", Set.of(
						"it.unive.jlisa.jlisa.testcases.case_1.Case1Application",
						"it.unive.jlisa.jlisa.testcases.case_1.controllers.Controller"),
						List.of()),
				Arguments.of(Track.WEBMVC, "case-2", Set.of(
						"it.unive.jlisa.jlisa.testcases.case_2.Case2Application",
						"it.unive.jlisa.jlisa.testcases.case_2.controllers.UserController"),
						List.of()),
				Arguments.of(Track.WEBMVC, "case-3", Set.of(
						"it.unive.jlisa.jlisa.testcases.case_3.Case3Application",
						"it.unive.jlisa.jlisa.testcases.case_3.controllers.ClientLayer",
						"it.unive.jlisa.jlisa.testcases.case_3.controllers.PublicLayer"),
						List.of()),
				Arguments.of(Track.WEBMVC, "case-4", Set.of(
						"it.unive.jlisa.jlisa.testcases.case_4.Case4Application",
						"it.unive.jlisa.jlisa.testcases.case_4.controllers.Controller"),
						List.of()),
				Arguments.of(Track.WEBMVC, "case-5", Set.of(
						"it.unive.jlisa.jlisa.testcases.case_5.Case5Application",
						"it.unive.jlisa.jlisa.testcases.case_5.controllers.ClassMappingWithoutPath",
						"it.unive.jlisa.jlisa.testcases.case_5.controllers.NoClassMapping"),
						List.of()),
				Arguments.of(Track.SECURITY, "case-1", Set.of(
						SECURITY_PACKAGE + "Application",
						SECURITY_PACKAGE + "PagesController",
						SECURITY_PACKAGE + "SecurityConfig"),
						List.of("UserDetailsService does not exist in the program"
								+ " (referenced at 'SecurityConfig.java':61:1-61:18)")),
				Arguments.of(Track.SECURITY, "case-2", Set.of(
						SECURITY_PACKAGE + "Application",
						SECURITY_PACKAGE + "PagesController",
						SECURITY_PACKAGE + "SecurityConfig"),
						List.of()),
				Arguments.of(Track.SECURITY, "case-3", Set.of(
						SECURITY_PACKAGE + "Application",
						SECURITY_PACKAGE + "ReportsController",
						SECURITY_PACKAGE + "SecurityConfig",
						SECURITY_PACKAGE + "ShopController"),
						List.of()),
				Arguments.of(Track.SECURITY, "case-4", Set.of(
						SECURITY_PACKAGE + "Application",
						SECURITY_PACKAGE + "PagesController",
						SECURITY_PACKAGE + "SecurityConfig",
						SECURITY_PACKAGE + "SecurityPaths"),
						List.of()));
	}

	@ParameterizedTest(name = "{0} {1}")
	@MethodSource("units")
	public void extractsClasses(
			Track track,
			String name,
			Set<String> expected,
			List<String> parseExceptions)
			throws IOException {
		SpringFrontend frontend = new SpringFrontend();
		Unit[] classes = frontend.parse(track.sourceRoot(name, cases).toString());

		Set<String> classNames = Arrays.stream(classes)
				.map(Unit::getName)
				.collect(Collectors.toSet());

		assertEquals(expected, classNames);
		assertEquals(parseExceptions, frontend.getParseExceptions().stream()
				.map(Throwable::getMessage)
				.toList(), "parse exceptions");
	}

	public static void unzip(
			Path zip,
			Path into)
			throws IOException {
		if (!Files.isRegularFile(zip))
			throw new IOException("missing test case archive: " + zip.toAbsolutePath());

		try (ZipInputStream zis = new ZipInputStream(Files.newInputStream(zip))) {
			ZipEntry entry;
			while ((entry = zis.getNextEntry()) != null) {
				if (entry.getName().startsWith("__MACOSX/"))
					continue;

				Path out = into.resolve(entry.getName()).normalize();
				if (!out.startsWith(into))
					throw new IOException("unsafe zip entry outside " + into + ": " + entry.getName());

				if (entry.isDirectory())
					Files.createDirectories(out);
				else {
					Files.createDirectories(out.getParent());
					Files.copy(zis, out, StandardCopyOption.REPLACE_EXISTING);
				}
			}
		}
	}
}
