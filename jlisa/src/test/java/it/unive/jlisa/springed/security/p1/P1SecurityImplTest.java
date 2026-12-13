package it.unive.jlisa.springed.security.p1;

import static org.junit.jupiter.api.Assertions.assertEquals;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import it.unive.jlisa.springed.SpringFrontendTest.Track;
import it.unive.jlisa.springed.exceptions.UnsupportedChainElementException;
import it.unive.jlisa.springed.frontend.SpringFrontend;
import it.unive.jlisa.springed.security.p1.accesspolicy.AccessPolicy;
import it.unive.jlisa.springed.security.p1.accesspolicy.ChainEntry;
import it.unive.jlisa.springed.security.p1.accesspolicy.Configurator;
import it.unive.jlisa.springed.security.p1.accesspolicy.Decision;
import it.unive.jlisa.springed.security.p1.accesspolicy.Rule;
import it.unive.jlisa.springed.security.p1.accesspolicy.RuleMatcher;
import it.unive.lisa.program.Unit;
import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

public class P1SecurityImplTest {

	private static final String CONFIG = "com.example.spring.security.SecurityConfig::";

	private static final String BASIC = "HTTP_BASIC(org.springframework.security.config.Customizer::withDefaults())";

	@TempDir
	Path cases;

	private static Stream<Arguments> chains() {
		return Stream.of(
				Arguments.of("case-1", List.of(
						"1 " + CONFIG + "apiChain",
						"2 " + CONFIG + "adminChain",
						"3 " + CONFIG + "publicChain",
						"4 " + CONFIG + "defaultChain")),
				Arguments.of("case-2", List.of(
						"1 " + CONFIG + "decisionsChain")),
				Arguments.of("case-3", List.of(
						"1 " + CONFIG + "matchersChain")),
				Arguments.of("case-4", List.of(
						"1 " + CONFIG + "whitelistChain",
						"2 " + CONFIG + "constantsClassChain",
						"3 " + CONFIG + "lambdaLocalChain",
						"4 " + CONFIG + "mixedChain")));
	}

	private static Stream<Arguments> accessPolicies() {
		return Stream.of(
				Arguments.of("case-1", List.of(
						"1 apiChain {securityMatchers [/api/**], authentication [" + BASIC + "]}",
						"  1 [/api/public/**] -> PERMIT_ALL",
						"  2 anyRequest -> HAS_ROLE [API]",
						"2 adminChain {securityMatchers [/admin/**], authentication [" + BASIC + "]}",
						"  1 [/admin/audit/**] -> HAS_ROLE [AUDITOR]",
						"  2 anyRequest -> HAS_ROLE [ADMIN]",
						"3 publicChain {securityMatchers [/public/**]}",
						"  1 anyRequest -> PERMIT_ALL",
						"4 defaultChain {authentication [" + BASIC + "]}",
						"  1 [/status] -> PERMIT_ALL",
						"  2 anyRequest -> AUTHENTICATED"),
						List.of()),
				Arguments.of("case-2", List.of(
						"1 decisionsChain {}",
						"  1 [/public/**] -> PERMIT_ALL",
						"  2 [/guest/**] -> ANONYMOUS",
						"  3 [/admin/**] -> HAS_ROLE [ADMIN]",
						"  4 [/reports/**] -> HAS_ANY_ROLE [ADMIN, MANAGER, AUDITOR, ANALYST]",
						"  5 [/users/{username}/**] -> HAS_VARIABLE [username] (authentication -> authentication.getName())",
						"  6 [/orders/{customer}/**] -> HAS_VARIABLE [customer] (authentication -> {\n"
								+ "  String name=authentication.getName();\n"
								+ "  return name;\n"
								+ "})",
						"  7 [/signup/**] -> not AUTHENTICATED",
						"  8 [/staff/**] -> not HAS_ROLE [BANNED]",
						"  9 [/reviews/{author}/**] -> not HAS_VARIABLE [author] (authentication -> authentication.getName())",
						"  10 anyRequest -> AUTHENTICATED"),
						List.of()),
				Arguments.of("case-3", List.of(
						"1 matchersChain {}",
						"  1 OPTIONS [] -> PERMIT_ALL",
						"  2 opaque(atCommonLocations(org.springframework.boot.security.autoconfigure.web.servlet.PathRequest::toStaticResources())) -> PERMIT_ALL",
						"  3 opaque(org.springframework.boot.security.autoconfigure.actuate.web.servlet.EndpointRequest::to(\"health\")) -> PERMIT_ALL",
						"  4 opaque(org.springframework.boot.security.autoconfigure.actuate.web.servlet.EndpointRequest::toAnyEndpoint()) -> HAS_ROLE [OPS]",
						"  5 GET [/products/**] -> PERMIT_ALL",
						"  6 POST [/products/**] -> HAS_ROLE [EDITOR]",
						"  7 PUT [/products/** || /orders/**] -> HAS_ROLE [EDITOR]",
						"  8 DELETE [/products/**] -> HAS_ROLE [ADMIN]",
						"  9 opaque(org.springframework.security.web.util.matcher.RegexRequestMatcher::regexMatcher(\"/reports/[0-9]+\")) -> HAS_ROLE [AUDITOR]",
						"  10 [/orders/** || /reports/**] -> AUTHENTICATED",
						"  11 anyRequest -> DENY_ALL"),
						List.of()),
				Arguments.of("case-4", List.of(
						"1 whitelistChain {securityMatchers [/api/**], authentication [" + BASIC + "]}",
						"  1 [/api/auth/** || /api/docs/**] -> PERMIT_ALL",
						"  2 anyRequest -> HAS_ROLE [API]",
						"2 constantsClassChain {securityMatchers [/admin/**], authentication [" + BASIC + "]}",
						"  1 [/admin/health || /admin/info] -> PERMIT_ALL",
						"  2 anyRequest -> HAS_ROLE [ADMIN]",
						"3 lambdaLocalChain partial {}",
						"4 mixedChain {authentication [" + BASIC + "]}",
						"  1 [/status || /public/** || /welcome] -> PERMIT_ALL",
						"  2 anyRequest -> AUTHENTICATED"),
						List.of("No assignment found for variable: auditPaths")));
	}

	@ParameterizedTest(name = "{0}")
	@MethodSource("chains")
	public void collectsChains(
			String name,
			List<String> expected)
			throws IOException {
		SpringFrontend frontend = new SpringFrontend();
		Unit[] units = frontend.parse(Track.SECURITY.sourceRoot(name, cases).toString());

		AccessPolicy policy = new P1SecurityImpl(frontend.getParserContext(), frontend.getEnvironment()).p1(units);

		assertEquals(lines(expected.stream()), lines(policy.getChainEntries().stream()
				.map(entry -> entry.getPosition() + " " + entry.getMethodName())));
	}

	@ParameterizedTest(name = "{0}")
	@MethodSource("accessPolicies")
	public void buildsAccessPolicy(
			String name,
			List<String> expected,
			List<String> unsupported)
			throws IOException {
		SpringFrontend frontend = new SpringFrontend();
		Unit[] units = frontend.parse(Track.SECURITY.sourceRoot(name, cases).toString());

		AccessPolicy policy = new P1SecurityImpl(frontend.getParserContext(), frontend.getEnvironment()).p1(units);

		assertEquals(lines(expected.stream()), lines(policy.getChainEntries().stream()
				.flatMap(P1SecurityImplTest::renderChain)));
		assertEquals(unsupported, frontend.getParseExceptions().stream()
				.filter(UnsupportedChainElementException.class::isInstance)
				.map(UnsupportedChainElementException.class::cast)
				.map(exception -> exception.getMessage() + ": " + exception.getElement())
				.toList(), "unsupported chain elements");
	}

	@Test
	public void serializesAccessPolicy() throws IOException {
		SpringFrontend frontend = new SpringFrontend();
		Unit[] units = frontend.parse(Track.SECURITY.sourceRoot("case-1", cases).toString());

		AccessPolicy policy = new P1SecurityImpl(frontend.getParserContext(), frontend.getEnvironment()).p1(units);

		JsonNode json = new ObjectMapper().valueToTree(policy);
		assertEquals(1, json.size(), () -> "unexpected fields: " + json);
		assertEquals(4, json.get("chainEntries").size(), () -> "unexpected chains: " + json);
		assertEquals(new ObjectMapper().readTree("""
				{
				"position" : 1,
				"method" : "com.example.spring.security.SecurityConfig::apiChain",
				"securityMatchers" : [ "/api/**" ],
				"rules" : [
				{
				"position" : 1,
				"matcher" : {
				"type" : "PATH",
				"httpMethod" : null,
				"patterns" : [ "/api/public/**" ],
				"opaqueSource" : null
				},
				"decision" : {
				"type" : "PERMIT_ALL",
				"arguments" : [ ],
				"negated" : false,
				"source" : null
				}
				},
				{
				"position" : 2,
				"matcher" : {
				"type" : "ANY_REQUEST",
				"httpMethod" : null,
				"patterns" : [ ],
				"opaqueSource" : null
				},
				"decision" : {
				"type" : "HAS_ROLE",
				"arguments" : [ "API" ],
				"negated" : false,
				"source" : null
				}
				}
				],
				"authenticationConfigurators" : [
				{
				"type" : "HTTP_BASIC",
				"source" : "org.springframework.security.config.Customizer::withDefaults()"
				}
				],
				"settings" : [ ],
				"partial" : false
				}"""), json.get("chainEntries").get(0));
	}

	private static String lines(
			Stream<String> lines) {
		return lines.collect(Collectors.joining("\n"));
	}

	private static Stream<String> renderChain(
			ChainEntry entry) {
		List<String> attributes = new ArrayList<>();
		append(attributes, "securityMatchers", entry.getSecurityMatchers(), " || ");
		append(attributes, "authentication", configurators(entry.getAuthenticationConfigurators()), ", ");
		append(attributes, "settings", configurators(entry.getSettings()), ", ");

		String chain = entry.getPosition() + " " + entry.getMethod().getName()
				+ (entry.isPartial() ? " partial" : "")
				+ attributes.stream().collect(Collectors.joining(", ", " {", "}"));
		return Stream.concat(Stream.of(chain), entry.getRules().stream().map(P1SecurityImplTest::renderRule));
	}

	private static String renderRule(
			Rule rule) {
		return "  " + rule.getPosition() + " " + renderMatcher(rule.getMatcher()) + " -> "
				+ renderDecision(rule.getDecision());
	}

	private static String renderMatcher(
			RuleMatcher matcher) {
		return switch (matcher.getType()) {
		case ANY_REQUEST -> "anyRequest";
		case OPAQUE -> "opaque(" + matcher.getOpaqueSource() + ")";
		case PATH -> (matcher.getHttpMethod() == null ? "" : matcher.getHttpMethod() + " ")
				+ bracketed(matcher.getPatterns(), " || ");
		};
	}

	private static String renderDecision(
			Decision decision) {
		StringBuilder builder = new StringBuilder();
		if (decision.isNegated())
			builder.append("not ");
		builder.append(decision.getType());
		if (!decision.getArguments().isEmpty())
			builder.append(' ').append(bracketed(decision.getArguments(), ", "));
		if (decision.getSource() != null)
			builder.append(" (").append(decision.getSource()).append(')');
		return builder.toString();
	}

	private static List<String> configurators(
			List<Configurator> configurators) {
		return configurators.stream()
				.map(configurator -> configurator.getType() + "(" + configurator.getSource() + ")")
				.toList();
	}

	private static void append(
			List<String> attributes,
			String attribute,
			List<String> values,
			String separator) {
		if (!values.isEmpty())
			attributes.add(attribute + " " + bracketed(values, separator));
	}

	private static String bracketed(
			List<String> values,
			String separator) {
		return values.stream().collect(Collectors.joining(separator, "[", "]"));
	}
}
