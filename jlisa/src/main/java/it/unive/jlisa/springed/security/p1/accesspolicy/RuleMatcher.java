package it.unive.jlisa.springed.security.p1.accesspolicy;

import java.util.List;

public class RuleMatcher {

	private final MatcherType type;
	private final HttpMethod httpMethod;
	private final List<String> patterns;
	private final String opaqueSource;

	private RuleMatcher(
			MatcherType type,
			HttpMethod httpMethod,
			List<String> patterns,
			String opaqueSource) {
		this.type = type;
		this.httpMethod = httpMethod;
		this.patterns = patterns;
		this.opaqueSource = opaqueSource;
	}

	public static RuleMatcher anyRequest() {
		return new RuleMatcher(MatcherType.ANY_REQUEST, null, List.of(), null);
	}

	public static RuleMatcher path(
			HttpMethod httpMethod,
			List<String> patterns) {
		return new RuleMatcher(MatcherType.PATH, httpMethod, patterns, null);
	}

	public static RuleMatcher opaque(
			String opaqueSource) {
		return new RuleMatcher(MatcherType.OPAQUE, null, List.of(), opaqueSource);
	}

	public String getOpaqueSource() {
		return opaqueSource;
	}

	public List<String> getPatterns() {
		return patterns;
	}

	public HttpMethod getHttpMethod() {
		return httpMethod;
	}

	public MatcherType getType() {
		return type;
	}
}
