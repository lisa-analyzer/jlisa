package it.unive.jlisa.springed.security.p1.util;

import static it.unive.jlisa.springed.security.p1.accesspolicy.Configurator.configuratorTypeOf;
import static it.unive.jlisa.springed.security.p1.util.Calls.*;

import it.unive.jlisa.program.cfg.expression.JavaUnresolvedCall;
import it.unive.jlisa.program.cfg.statement.global.JavaAccessGlobal;
import it.unive.jlisa.springed.cfg.JavaLambda;
import it.unive.jlisa.springed.exceptions.UnsupportedChainElementException;
import it.unive.jlisa.springed.security.p1.accesspolicy.*;
import it.unive.lisa.program.cfg.CFG;
import it.unive.lisa.program.cfg.statement.Expression;
import it.unive.lisa.program.cfg.statement.Statement;
import it.unive.lisa.program.cfg.statement.VariableRef;
import it.unive.lisa.program.cfg.statement.call.UnresolvedCall;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

public class ChainEntryBuilder {

	private static final String HTTP_METHOD_TYPE = "org.springframework.http.HttpMethod";

	private final int position;
	private final CFG method;
	private final ValueResolver valueResolver;

	private final List<String> securityMatchers = new ArrayList<>();
	private final List<Rule> rules = new ArrayList<>();
	private final List<Configurator> authenticationConfigurators = new ArrayList<>();
	private final List<Configurator> settings = new ArrayList<>();

	public ChainEntryBuilder(
			int position,
			CFG method,
			ValueResolver valueResolver) {
		this.position = position;
		this.method = method;
		this.valueResolver = valueResolver;
	}

	public ChainEntry build(
			VariableRef httpSecurityRef) {
		List<JavaUnresolvedCall> httpSecurityCalls = getHttpSecurityCalls(httpSecurityRef);

		for (JavaUnresolvedCall call : httpSecurityCalls) {
			String callName = call.getTargetName();

			switch (callName) {
			case SECURITY_MATCHER:
				Expression[] arguments = argumentsOf(call);
				List<String> patterns = valueResolver.read(arguments, method);

				securityMatchers.addAll(patterns);
				break;

			case AUTHORIZE_HTTP_REQUESTS:
				Expression firstArgument = firstArgumentOf(call);

				if (!(firstArgument instanceof JavaLambda customizer))
					throw new UnsupportedChainElementException("Unsupported authorizeHttpRequests customizer",
							call.toString());
				addRules(customizer);
				break;

			case BUILD:
				break;

			default:
				Configurator configurator = new Configurator(configuratorTypeOf(callName), readSource(call));
				if (configurator.getType().isAuthentication())
					this.authenticationConfigurators.add(configurator);
				else
					this.settings.add(configurator);
			}
		}

		return new ChainEntry(position, method.getDescriptor(), securityMatchers, rules, authenticationConfigurators,
				settings);
	}

	private static String readSource(
			JavaUnresolvedCall call) {
		List<String> sources = new ArrayList<>();
		for (Expression argument : argumentsOf(call)) {
			if (argument instanceof JavaLambda lambda)
				sources.add(lambda.getSourceText());
			else
				sources.add(argument.toString());
		}

		return String.join(", ", sources);
	}

	private void addRules(
			JavaLambda customizer) {
		List<JavaUnresolvedCall> registryCalls = getRegistryCalls(customizer);
		for (JavaUnresolvedCall call : registryCalls) {

			String callName = call.getTargetName();
			if (isDecision(callName)) {
				JavaUnresolvedCall matcherCall = receiverCallOf(call);

				boolean negated = matcherCall.getTargetName().equals(NOT);
				if (negated)
					matcherCall = receiverCallOf(matcherCall);

				RuleMatcher matcher = readMatcher(matcherCall);
				Decision decision = readDecision(call, negated);
				Rule rule = new Rule(this.rules.size() + 1, matcher, decision);

				this.rules.add(rule);
			}
		}
	}

	private static JavaUnresolvedCall receiverCallOf(
			JavaUnresolvedCall call) {
		if (!(receiverOf(call) instanceof JavaUnresolvedCall receiverCall))
			throw new UnsupportedChainElementException("Unsupported registry call", call.getTargetName());
		return receiverCall;
	}

	private List<JavaUnresolvedCall> getHttpSecurityCalls(
			VariableRef httpSecurityRef) {
		List<JavaUnresolvedCall> calls = new ArrayList<>();

		List<Statement> chainMethodStatements = new ArrayList<>(httpSecurityRef.getCFG().getNodes());
		for (Statement statement : chainMethodStatements) {
			List<JavaUnresolvedCall> statementCalls = callChainOf(statement);

			if (!statementCalls.isEmpty()
					&& receiverOf(statementCalls.getFirst()) instanceof VariableRef root
					&& root.getName().equals(httpSecurityRef.getName()))
				calls.addAll(statementCalls);
		}

		return calls;
	}

	private List<JavaUnresolvedCall> getRegistryCalls(
			JavaLambda customizer) {
		List<JavaUnresolvedCall> calls = new ArrayList<>();
		for (Statement statement : customizer.getLambdaCfg().getNodes())
			calls.addAll(callChainOf(statement));

		return calls;
	}

	private RuleMatcher readMatcher(
			JavaUnresolvedCall matcherCall) {
		String matcherName = matcherCall.getTargetName();
		return switch (matcherName) {
		case ANY_REQUEST -> RuleMatcher.anyRequest();
		case REQUEST_MATCHERS -> readRequestMatchers(matcherCall);
		default -> throw new UnsupportedChainElementException("Unsupported matcher", matcherName);
		};
	}

	private RuleMatcher readRequestMatchers(
			JavaUnresolvedCall matcherCall) {
		Expression[] matcherExpressions = argumentsOf(matcherCall);
		if (matcherExpressions.length > 0 && matcherExpressions[0] instanceof UnresolvedCall matcherArgument)
			return RuleMatcher.opaque(matcherArgument.toString());

		HttpMethod httpMethod = httpMethodOf(matcherExpressions);
		if (httpMethod != null)
			matcherExpressions = Arrays.copyOfRange(matcherExpressions, 1, matcherExpressions.length);

		List<String> patterns = valueResolver.read(matcherExpressions, method);
		return RuleMatcher.path(httpMethod, patterns);
	}

	private static HttpMethod httpMethodOf(
			Expression[] matcherExpressions) {
		if (matcherExpressions.length > 0
				&& matcherExpressions[0] instanceof JavaAccessGlobal matcherMethod
				&& matcherMethod.getContainer().getName().equals(HTTP_METHOD_TYPE))
			return HttpMethod.valueOf(matcherMethod.getTarget().getName());

		return null;
	}

	private Decision readDecision(
			JavaUnresolvedCall decisionCall,
			boolean negated) {
		DecisionType type = DecisionType.fromMethodName(decisionCall.getTargetName());
		return switch (type) {
		case OPAQUE -> Decision.opaque(readAccessSource(decisionCall), negated);
		case HAS_VARIABLE -> Decision.hasVariable(readDecisionArguments(decisionCall),
				readHasVariableValue(decisionCall), negated);
		default -> Decision.of(type, readDecisionArguments(decisionCall), negated);
		};
	}

	private List<String> readDecisionArguments(
			JavaUnresolvedCall decisionCall) {
		return valueResolver.read(argumentsOf(decisionCall), method);
	}

	private static String readHasVariableValue(
			JavaUnresolvedCall hasVariableCall) {
		if (!(hasVariableCall.getParentStatement() instanceof JavaUnresolvedCall equalToCall)
				|| !equalToCall.getTargetName().equals(EQUAL_TO))
			throw new UnsupportedChainElementException("hasVariable not followed by equalTo",
					hasVariableCall.toString());

		Expression equalToArgument = firstArgumentOf(equalToCall);
		if (!(equalToArgument instanceof JavaLambda lambda))
			throw new UnsupportedChainElementException("equalTo contains unsupported non-lambda value",
					equalToArgument.toString());

		return lambda.getSourceText();
	}

	private static String readAccessSource(
			JavaUnresolvedCall accessCall) {
		Expression accessArgument = firstArgumentOf(accessCall);
		if (accessArgument instanceof JavaLambda lambda)
			return lambda.getSourceText();

		return accessArgument.toString();
	}
}
