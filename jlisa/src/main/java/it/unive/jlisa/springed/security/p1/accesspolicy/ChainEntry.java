package it.unive.jlisa.springed.security.p1.accesspolicy;

import com.fasterxml.jackson.annotation.JsonIgnore;
import com.fasterxml.jackson.annotation.JsonProperty;
import com.fasterxml.jackson.annotation.JsonPropertyOrder;
import it.unive.lisa.program.cfg.CodeMemberDescriptor;
import java.util.List;

@JsonPropertyOrder({ "position", "method" })
public class ChainEntry {

	private final int position;
	private final CodeMemberDescriptor method;
	private final List<String> securityMatchers;
	private final List<Rule> rules;
	private final List<Configurator> authenticationConfigurators;
	private final List<Configurator> settings;
	private final boolean partial;

	public ChainEntry(
			int position,
			CodeMemberDescriptor method,
			List<String> securityMatchers,
			List<Rule> rules,
			List<Configurator> authenticationConfigurators,
			List<Configurator> settings) {
		this(position, method, securityMatchers, rules, authenticationConfigurators, settings, false);
	}

	public ChainEntry(
			int position,
			CodeMemberDescriptor method) {
		this(position, method, List.of(), List.of(), List.of(), List.of(), true);
	}

	private ChainEntry(
			int position,
			CodeMemberDescriptor method,
			List<String> securityMatchers,
			List<Rule> rules,
			List<Configurator> authenticationConfigurators,
			List<Configurator> settings,
			boolean partial) {
		this.position = position;
		this.method = method;
		this.securityMatchers = securityMatchers;
		this.rules = rules;
		this.authenticationConfigurators = authenticationConfigurators;
		this.settings = settings;
		this.partial = partial;
	}

	public int getPosition() {
		return this.position;
	}

	@JsonIgnore
	public CodeMemberDescriptor getMethod() {
		return this.method;
	}

	@JsonProperty("method")
	public String getMethodName() {
		return this.method.getFullName();
	}

	public List<Rule> getRules() {
		return this.rules;
	}

	public List<String> getSecurityMatchers() {
		return this.securityMatchers;
	}

	public List<Configurator> getAuthenticationConfigurators() {
		return this.authenticationConfigurators;
	}

	public List<Configurator> getSettings() {
		return this.settings;
	}

	public boolean isPartial() {
		return this.partial;
	}
}
