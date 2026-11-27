package it.unive.jlisa.program.java.constructs.lists;

import it.unive.lisa.program.cfg.CFG;
import it.unive.lisa.program.cfg.CodeLocation;
import it.unive.lisa.program.cfg.statement.Expression;

/**
 * {@code List::addAll(int, Collection)}: as {@link ListInsertElements}, but
 * the argument is a collection, and it raises a {@code NullPointerException}
 * if it is null.
 */
public class ListInsertAll extends ListInsertElements {

	public ListInsertAll(
			CFG cfg,
			CodeLocation location,
			Expression... params) {
		super(cfg, location, params);
	}

	public static ListInsertAll build(
			CFG cfg,
			CodeLocation location,
			Expression... params) {
		return new ListInsertAll(cfg, location, params);
	}

	@Override
	protected boolean collectionArgument() {
		return true;
	}
}
