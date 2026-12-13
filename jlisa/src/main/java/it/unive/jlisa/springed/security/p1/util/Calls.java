package it.unive.jlisa.springed.security.p1.util;

import it.unive.jlisa.program.cfg.expression.JavaUnresolvedCall;
import it.unive.jlisa.program.cfg.statement.JavaReturn;
import it.unive.jlisa.springed.exceptions.UnsupportedChainElementException;
import it.unive.lisa.program.cfg.statement.Expression;
import it.unive.lisa.program.cfg.statement.Statement;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Set;

public class Calls {

	public static final String ANY_REQUEST = "anyRequest";
	public static final String REQUEST_MATCHERS = "requestMatchers";
	public static final String EQUAL_TO = "equalTo";
	public static final String NOT = "not";
	private static final Set<String> NON_DECISIONS = Set.of(ANY_REQUEST, REQUEST_MATCHERS, EQUAL_TO, NOT);

	public static final String SECURITY_MATCHER = "securityMatcher";
	public static final String AUTHORIZE_HTTP_REQUESTS = "authorizeHttpRequests";
	public static final String BUILD = "build";

	private Calls() {
	}

	public static boolean isDecision(
			String callName) {
		return !NON_DECISIONS.contains(callName);
	}

	public static Expression[] argumentsOf(
			JavaUnresolvedCall call) {
		Expression[] subExpressions = call.getSubExpressions();
		return Arrays.copyOfRange(subExpressions, 1, subExpressions.length);
	}

	public static Expression receiverOf(
			JavaUnresolvedCall call) {
		return call.getSubExpressions()[0];
	}

	public static Expression firstArgumentOf(
			JavaUnresolvedCall call) {
		Expression[] subExpressions = call.getSubExpressions();
		if (subExpressions.length < 2)
			throw new UnsupportedChainElementException("Call without arguments", call.getTargetName());
		return subExpressions[1];
	}

	public static List<JavaUnresolvedCall> callChainOf(
			Statement statement) {
		List<JavaUnresolvedCall> calls = new ArrayList<>();
		Statement current = statement instanceof JavaReturn ret ? ret.getSubExpression() : statement;
		while (current instanceof JavaUnresolvedCall call) {
			calls.add(call);
			current = receiverOf(call);
		}
		return calls.reversed();
	}
}
