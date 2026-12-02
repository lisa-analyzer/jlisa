package it.unive.jlisa.frontend;

import it.unive.jlisa.program.type.JavaClassType;
import it.unive.jlisa.program.type.JavaInterfaceType;
import it.unive.jlisa.program.type.JavaReferenceType;
import it.unive.lisa.analysis.AbstractDomain;
import it.unive.lisa.analysis.AbstractLattice;
import it.unive.lisa.analysis.AnalysisState;
import it.unive.lisa.analysis.SemanticException;
import it.unive.lisa.analysis.StatementStore;
import it.unive.lisa.interprocedural.InterproceduralAnalysis;
import it.unive.lisa.lattices.ExpressionSet;
import it.unive.lisa.lattices.InverseSetLattice;
import it.unive.lisa.program.cfg.CodeMember;
import it.unive.lisa.program.cfg.statement.Expression;
import it.unive.lisa.program.cfg.statement.Statement;
import it.unive.lisa.program.cfg.statement.call.Call.CallType;
import it.unive.lisa.program.cfg.statement.call.UnresolvedCall;
import it.unive.lisa.symbolic.value.Skip;
import it.unive.lisa.util.representation.StringRepresentation;
import it.unive.lisa.util.representation.StructuredRepresentation;
import java.util.Collection;
import java.util.Collections;
import java.util.HashSet;
import java.util.Set;
import java.util.TreeSet;

public class InitializedClassSet extends InverseSetLattice<InitializedClassSet, String> {

	public static final String INFO_KEY = "clinit";

	public static final String SUFFIX_CLINIT = "_clinit";

	public InitializedClassSet() {
		super(new TreeSet<String>(), false);
	}

	public InitializedClassSet(
			Set<String> elements) {
		super(elements, elements.isEmpty());
	}

	/**
	 * Builds the lattice.
	 *
	 * @param elements the elements that are contained in the lattice
	 * @param isTop    whether or not this is the top or bottom element of the
	 *                     lattice, valid only if the set of elements is empty
	 */
	public InitializedClassSet(
			Set<String> elements,
			boolean isTop) {
		super(elements, isTop);
	}

	@Override
	public InitializedClassSet wideningAux(
			InitializedClassSet other)
			throws SemanticException {
		return other.elements.containsAll(elements) ? other : top();
	}

	@Override
	public InitializedClassSet top() {
		return new InitializedClassSet(Collections.emptySet(), true);
	}

	@Override
	public InitializedClassSet bottom() {
		return new InitializedClassSet(Collections.emptySet(), false);
	}

	@Override
	public InitializedClassSet mk(
			Set<String> set) {
		return new InitializedClassSet(set);
	}

	/**
	 * Adds a new String to this set. This method has no side effect: a new
	 * {@link InitializedClassSet} is created, modified and returned.
	 * 
	 * @param id the identifier to add
	 * 
	 * @return the new set
	 */
	public InitializedClassSet add(
			String id) {
		Set<String> res = new HashSet<>(elements);
		res.add(id);
		return new InitializedClassSet(res);
	}

	@Override
	public StructuredRepresentation representation() {
		if (isTop())
			return new StringRepresentation("{}");
		return super.representation();
	}

	/**
	 * Yields whether the class of the given type is initialized (or being
	 * initialized) in the given state.
	 *
	 * @param <A>     the kind of lattice of the state
	 * @param state   the state
	 * @param reftype the (reference to the) type of the class
	 *
	 * @return whether the class is initialized
	 */
	public static <A extends AbstractLattice<A>> boolean isInitialized(
			AnalysisState<A> state,
			JavaReferenceType reftype) {
		InitializedClassSet info = state.getExecutionInfo(InitializedClassSet.INFO_KEY, InitializedClassSet.class);
		return info != null && info.contains(reftype.getInnerType().toString());
	}

	/**
	 * Yields the given state where the class of the given type is initialized
	 * (or being initialized).
	 *
	 * @param <A>     the kind of lattice of the state
	 * @param state   the state
	 * @param reftype the (reference to the) type of the class
	 *
	 * @return the state where the class is initialized
	 *
	 * @throws SemanticException if something goes wrong while storing the
	 *                               information
	 */
	public static <A extends AbstractLattice<A>> AnalysisState<A> markInitialized(
			AnalysisState<A> state,
			JavaReferenceType reftype)
			throws SemanticException {
		InitializedClassSet info = state.getExecutionInfo(InitializedClassSet.INFO_KEY, InitializedClassSet.class);
		if (info == null)
			info = new InitializedClassSet();
		return state.storeExecutionInfo(InitializedClassSet.INFO_KEY, info.add(reftype.getInnerType().toString()));
	}

	public static <A extends AbstractLattice<A>, D extends AbstractDomain<A>> AnalysisState<A> initialize(
			AnalysisState<A> state,
			JavaReferenceType reftype,
			Statement init,
			InterproceduralAnalysis<A, D> interprocedural)
			throws SemanticException {

		// an unreachable state carries no fixpoint information, and no class
		// initializer must be executed from it
		if (state.getExecutionInformation().isBottom())
			return state;

		AnalysisState<A> result = state;
		InitializedClassSet info = state.getExecutionInfo(InitializedClassSet.INFO_KEY, InitializedClassSet.class);
		if (info == null)
			info = new InitializedClassSet();

		// if needed, calling the class initializer (if the class has one)
		String className = reftype.getInnerType().toString();
		String simpleName = className.contains(".")
				? className.substring(className.lastIndexOf(".") + 1)
				: className;
		String name = simpleName + InitializedClassSet.SUFFIX_CLINIT;

		it.unive.lisa.program.CompilationUnit unit = JavaClassType.hasType(className)
				? JavaClassType.lookup(className).getUnit()
				: JavaInterfaceType.lookup(className).getUnit();
		Collection<CodeMember> target = unit.getCodeMembersByName(name);
		// we perform the call if (i) the clinit exits, (ii) we are not already
		// executing
		// it (to avoid recursion) and (iii) it has not been executed yet
		// condition (ii) might happen if the state goes to bottom
		// within the clinit, and we lose the information that we are executing
		// it
		if (!target.isEmpty() && target.iterator().next() != init.getCFG() && !info.contains(className)) {
			UnresolvedCall clinit = new UnresolvedCall(
					init.getCFG(),
					init.getLocation(),
					CallType.STATIC,
					className,
					name,
					new Expression[0]);

			result = state.storeExecutionInfo(InitializedClassSet.INFO_KEY, info.add(className));
			result.withExecutionExpression(new Skip(init.getLocation()));
			result = clinit.forwardSemanticsAux(interprocedural, result, new ExpressionSet[0],
					new StatementStore<>(result.bottom()));
		}

		return result;
	}
}
