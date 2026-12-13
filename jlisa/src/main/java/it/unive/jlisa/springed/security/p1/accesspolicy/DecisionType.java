package it.unive.jlisa.springed.security.p1.accesspolicy;

public enum DecisionType {

	OPAQUE,
	PERMIT_ALL,
	DENY_ALL,
	AUTHENTICATED,
	FULLY_AUTHENTICATED,
	REMEMBER_ME,
	ANONYMOUS,
	HAS_ROLE,
	HAS_ANY_ROLE,
	HAS_ALL_ROLES,
	HAS_AUTHORITY,
	HAS_ANY_AUTHORITY,
	HAS_ALL_AUTHORITIES,
	HAS_VARIABLE;

	public static DecisionType fromMethodName(
			String methodName) {
		try {
			return valueOf(methodName.replaceAll("([a-z0-9])([A-Z])", "$1_$2").toUpperCase());
		} catch (IllegalArgumentException ignored) {
			return OPAQUE;
		}
	}
}
