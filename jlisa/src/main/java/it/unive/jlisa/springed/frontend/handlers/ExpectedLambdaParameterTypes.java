package it.unive.jlisa.springed.frontend.handlers;

import java.util.Map;

public class ExpectedLambdaParameterTypes {

	public static final Map<String, String> SPRING_SECURITY = Map.of(
			"authorizeHttpRequests",
			"org.springframework.security.config.annotation.web.configurers.AuthorizeHttpRequestsConfigurer.AuthorizationManagerRequestMatcherRegistry");
}
