package it.unive.jlisa.program.cfg.expression;

import it.unive.jlisa.program.JavaLocation;
import it.unive.jlisa.program.cfg.JavaExceptions;
import it.unive.jlisa.program.type.JavaClassType;
import it.unive.jlisa.program.type.JavaReferenceType;
import it.unive.lisa.analysis.AbstractDomain;
import it.unive.lisa.analysis.AbstractLattice;
import it.unive.lisa.analysis.AnalysisState;
import it.unive.lisa.analysis.SemanticException;
import it.unive.lisa.analysis.StatementStore;
import it.unive.lisa.interprocedural.InterproceduralAnalysis;
import it.unive.lisa.program.cfg.CFG;
import it.unive.lisa.program.cfg.CodeLocation;
import it.unive.lisa.program.cfg.statement.Expression;
import it.unive.lisa.program.cfg.statement.Statement;
import it.unive.lisa.program.cfg.statement.UnaryExpression;
import it.unive.lisa.symbolic.SymbolicExpression;
import it.unive.lisa.type.Type;

/**
 * The unboxing of an operand of a numeric operator (e.g., {@code b + 1}, or
 * {@code -b}, where {@code b} is an {@code Integer}): the operand is the
 * primitive value wrapped by the object (JLS 5.6), and unboxing {@code null}
 * raises {@code NullPointerException} (JLS 5.1.8). See also
 * {@link JavaUnboxBoolean} for the conditions.
 */
public class JavaUnbox extends UnaryExpression {

	/**
	 * Builds the unboxing.
	 *
	 * @param cfg           the cfg that this expression belongs to
	 * @param location      the location where this expression is defined
	 * @param type          the primitive type of the unboxed value
	 * @param subExpression the unboxed expression
	 */
	public JavaUnbox(
			CFG cfg,
			CodeLocation location,
			Type type,
			Expression subExpression) {
		super(cfg, location, "unbox", type, subExpression);
	}

	/**
	 * Yields the given expression, used as an operand of a numeric operator,
	 * unboxed if its static type is a wrapper class.
	 *
	 * @param e the expression
	 *
	 * @return the operand
	 */
	public static Expression ifBoxed(
			Expression e) {
		if (e == null)
			return null;
		Type t = e.getStaticType();
		if (t instanceof JavaReferenceType ref && ref.getInnerType() instanceof JavaClassType inner
				&& JavaClassType.isWrapperType(inner))
			return new JavaUnbox(e.getCFG(), unboxed(e.getLocation()), JavaClassType.getUnwrappedType(inner), e);
		return e;
	}

	/**
	 * Yields whether the static type of the given expression is
	 * {@code String}.
	 *
	 * @param e the expression
	 *
	 * @return whether the expression is a string
	 */
	public static boolean isString(
			Expression e) {
		Type t = e.getStaticType();
		return t.isStringType() || t instanceof JavaReferenceType ref && ref.getInnerType().isStringType();
	}

	private static CodeLocation unboxed(
			CodeLocation location) {
		if (!(location instanceof JavaLocation loc))
			return location;
		// same source position as the unboxed expression, but a different
		// location, as no two statements can share one
		return new UnboxedLocation(loc);
	}

	/**
	 * The location of the unboxing of an expression: the source position of the
	 * expression, but a different location (not equal to it, and ordered after
	 * it, see {@link JavaLocation#compareTo}).
	 */
	private static final class UnboxedLocation
			extends
			JavaLocation {

		private UnboxedLocation(
				JavaLocation loc) {
			super(loc.getSourceFile(), loc.getLine(), loc.getCol(), loc.getEndLine(), loc.getEndCol());
		}

		@Override
		public String getCodeLocation() {
			return super.getCodeLocation() + "(unboxed)";
		}
	}

	@Override
	protected int compareSameClassAndParams(
			Statement o) {
		return 0;
	}

	@Override
	public <A extends AbstractLattice<A>, D extends AbstractDomain<A>> AnalysisState<A> fwdUnarySemantics(
			InterproceduralAnalysis<A, D> interprocedural,
			AnalysisState<A> state,
			SymbolicExpression expr,
			StatementStore<A> expressions)
			throws SemanticException {
		// unboxing null raises NullPointerException
		SymbolicExpression unboxed = JavaUnboxing.unbox(expr, getLocation());
		JavaExceptions.Raising<A, D> raising = new JavaExceptions.Raising<>(interprocedural, this,
				getSubExpression());
		state = JavaUnboxing.nonNull(raising, state, expr, unboxed);
		if (state.getExecutionState().isBottom())
			return raising.moveFrom(state.bottomExecution());
		return raising.moveFrom(interprocedural.getAnalysis().smallStepSemantics(state, unboxed,
				interprocedural.getCurrentContext(), this));
	}

	@Override
	public String toString() {
		return getSubExpression().toString();
	}
}
