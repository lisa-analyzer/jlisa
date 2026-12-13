package it.unive.jlisa.springed.exceptions;

import java.io.Serial;

public class UnsupportedChainElementException extends RuntimeException {

	@Serial
	private static final long serialVersionUID = 1L;

	private final String element;

	public UnsupportedChainElementException(
			String message,
			String element) {
		super(message);
		this.element = element;
	}

	public String getElement() {
		return element;
	}
}
