package it.unive.jlisa.springed.security.p1.accesspolicy;

import java.util.ArrayList;
import java.util.List;

public class AccessPolicy {

	private final List<ChainEntry> chainEntries = new ArrayList<>();

	public List<ChainEntry> getChainEntries() {
		return this.chainEntries;
	}

	public void insert(
			ChainEntry chainEntry) {
		this.chainEntries.add(chainEntry);
	}
}
