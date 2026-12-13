package it.unive.jlisa.springed.security.p1.accesspolicy;

import java.util.List;

public class Decision {

	private final DecisionType type;
	private final List<String> arguments;
	private final boolean negated;
	private final String source;

	private Decision(
			DecisionType type,
			List<String> arguments,
			boolean negated,
			String source) {
		this.type = type;
		this.arguments = arguments;
		this.negated = negated;
		this.source = source;
	}

	public static Decision of(
			DecisionType type,
			List<String> arguments,
			boolean negated) {
		return new Decision(type, arguments, negated, null);
	}

	public static Decision hasVariable(
			List<String> arguments,
			String valueSource,
			boolean negated) {
		return new Decision(DecisionType.HAS_VARIABLE, arguments, negated, valueSource);
	}

	public static Decision opaque(
			String opaqueSource,
			boolean negated) {
		return new Decision(DecisionType.OPAQUE, List.of(), negated, opaqueSource);
	}

	public boolean isNegated() {
		return negated;
	}

	public List<String> getArguments() {
		return arguments;
	}

	public DecisionType getType() {
		return type;
	}

	public String getSource() {
		return source;
	}
}
