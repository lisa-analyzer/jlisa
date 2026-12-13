package it.unive.jlisa.springed.security.p1.accesspolicy;

public class Rule {

	private final int position;
	private final RuleMatcher matcher;
	private final Decision decision;

	public Rule(
			int position,
			RuleMatcher matcher,
			Decision decision) {
		this.position = position;
		this.matcher = matcher;
		this.decision = decision;
	}

	public int getPosition() {
		return position;
	}

	public RuleMatcher getMatcher() {
		return matcher;
	}

	public Decision getDecision() {
		return decision;
	}
}
