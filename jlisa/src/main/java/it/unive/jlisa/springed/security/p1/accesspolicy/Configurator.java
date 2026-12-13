package it.unive.jlisa.springed.security.p1.accesspolicy;

import it.unive.jlisa.springed.exceptions.UnsupportedChainElementException;

public class Configurator {

	private final ConfiguratorType type;
	private final String source;

	public Configurator(
			ConfiguratorType type,
			String source) {
		this.type = type;
		this.source = source;
	}

	public static ConfiguratorType configuratorTypeOf(
			String callName) {
		try {
			return ConfiguratorType.fromMethodName(callName);
		} catch (IllegalArgumentException e) {
			throw new UnsupportedChainElementException("Unsupported chain call", callName);
		}
	}

	public ConfiguratorType getType() {
		return type;
	}

	public String getSource() {
		return source;
	}
}
