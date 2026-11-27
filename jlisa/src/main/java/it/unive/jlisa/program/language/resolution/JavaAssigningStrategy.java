package it.unive.jlisa.program.language.resolution;

import it.unive.jlisa.program.cfg.JavaExceptions;
import it.unive.jlisa.program.cfg.JavaParameter;
import it.unive.jlisa.program.cfg.expression.JavaNewArrayWithInitializer;
import it.unive.jlisa.program.cfg.expression.JavaNewObj;
import it.unive.jlisa.program.type.JavaClassType;
import it.unive.jlisa.program.type.JavaReferenceType;
import it.unive.lisa.analysis.AbstractDomain;
import it.unive.lisa.analysis.AbstractLattice;
import it.unive.lisa.analysis.Analysis;
import it.unive.lisa.analysis.AnalysisState;
import it.unive.lisa.analysis.SemanticException;
import it.unive.lisa.analysis.StatementStore;
import it.unive.lisa.interprocedural.InterproceduralAnalysis;
import it.unive.lisa.interprocedural.ScopeId;
import it.unive.lisa.lattices.ExpressionSet;
import it.unive.lisa.program.cfg.Parameter;
import it.unive.lisa.program.cfg.statement.Expression;
import it.unive.lisa.program.cfg.statement.call.Call;
import it.unive.lisa.program.language.parameterassignment.ParameterAssigningStrategy;
import it.unive.lisa.symbolic.SymbolicExpression;
import it.unive.lisa.symbolic.heap.AccessChild;
import it.unive.lisa.symbolic.heap.HeapDereference;
import it.unive.lisa.symbolic.value.BinaryExpression;
import it.unive.lisa.symbolic.value.Constant;
import it.unive.lisa.symbolic.value.GlobalVariable;
import it.unive.lisa.symbolic.value.Variable;
import it.unive.lisa.symbolic.value.operator.binary.TypeConv;
import it.unive.lisa.type.Type;
import it.unive.lisa.type.TypeTokenType;
import it.unive.lisa.type.Untyped;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.Set;
import org.apache.commons.lang3.tuple.Pair;

/**
 * A strategy that passes the parameters in the same order as they are
 * specified.
 * 
 * @author <a href="mailto:luca.negrini@unive.it">Luca Negrini</a>
 */
public class JavaAssigningStrategy
		implements
		ParameterAssigningStrategy {

	/**
	 * The singleton instance of this class.
	 */
	public static final JavaAssigningStrategy INSTANCE = new JavaAssigningStrategy();

	private JavaAssigningStrategy() {
	}

	@Override
	public <A extends AbstractLattice<A>, D extends AbstractDomain<A>> Pair<AnalysisState<A>, ExpressionSet[]> prepare(
			Call call,
			AnalysisState<A> callState,
			InterproceduralAnalysis<A, D> interprocedural,
			StatementStore<A> expressions,
			Parameter[] formals,
			ExpressionSet[] parameters)
			throws SemanticException {
		return doPrepare(call, callState, interprocedural, expressions, formals, parameters, true);
	}

	@Override
	public <A extends AbstractLattice<A>,
			D extends AbstractDomain<A>> Pair<AnalysisState<A>, ExpressionSet[]> prepareForNative(
					Call call,
					AnalysisState<A> callState,
					InterproceduralAnalysis<A, D> interprocedural,
					StatementStore<A> expressions,
					Parameter[] formals,
					ExpressionSet[] actuals)
					throws SemanticException {
		return doPrepare(call, callState, interprocedural, expressions, formals, actuals, false);
	}

	private <A extends AbstractLattice<A>,
			D extends AbstractDomain<A>> Pair<AnalysisState<A>, ExpressionSet[]> doPrepare(
					Call call,
					AnalysisState<A> callState,
					InterproceduralAnalysis<A, D> interprocedural,
					StatementStore<A> expressions,
					Parameter[] formals,
					ExpressionSet[] parameters,
					boolean assignFormals)
					throws SemanticException {

		// prepare the state for the call: assign the value to each parameter
		AnalysisState<A> prepared = callState;
		ArrayList<ExpressionSet> pars = new ArrayList<>(formals.length);
		for (int i = 0; i < formals.length; ++i) {
			if (i < parameters.length)
				pars.add(parameters[i]);
			else
				pars.add(new ExpressionSet());
		}
		boolean boxingUnboxingNeeded = false;

		Analysis<A, D> analysis = interprocedural.getAnalysis();
		ScopeId<A> context = interprocedural.getCurrentContext();

		for (int i = 0; i < formals.length; i++) {

			AnalysisState<A> temp = prepared.bottomExecution();

			JavaParameter formal = (JavaParameter) formals[i];
			boolean isLastParamAndVararg = (i == formals.length - 1) && formal.isVarargs();

			if (isLastParamAndVararg) {

				boolean alreadyArray = false;
				if (parameters.length == formals.length) {
					alreadyArray = true;
					for (SymbolicExpression expr : parameters[i]) {
						if (!expr.getStaticType().canBeAssignedTo(formal.getStaticType())) {
							alreadyArray = false;
							break;
						}
					}
				}

				if (alreadyArray) {
					if (assignFormals) {
						for (SymbolicExpression expr : parameters[i]) {
							temp = temp.lub(
									analysis.assign(
											prepared,
											formal.toSymbolicVariable(),
											expr,
											context, call));
						}
					} else {
						temp = temp.lub(prepared);
					}
				} else {
					int remainingCount = parameters.length - formals.length + 1;
					Expression[] callArgs = call.getParameters();

					Expression[] gatheredParameters = new Expression[remainingCount];
					ExpressionSet[] symbolicParams = new ExpressionSet[remainingCount];

					for (int j = 0; j < remainingCount; ++j) {
						gatheredParameters[j] = callArgs[i + j];
						symbolicParams[j] = parameters[i + j];
					}

					JavaNewArrayWithInitializer newArr = new JavaNewArrayWithInitializer(call.getCFG(),
							call.getLocation(), gatheredParameters, formal.getStaticType());
					// the synthetic array is not part of the cfg: it is
					// attached
					// to the call, so that the errors it raises are attributed
					// to the statement containing the call (the arguments keep
					// the call as their parent, as parents cannot change)
					newArr.setParentStatement(call);

					AnalysisState<A> arrInitialized = newArr.forwardSemanticsAux(interprocedural, prepared,
							symbolicParams, expressions);
					ExpressionSet arrayRefs = arrInitialized.getExecutionExpressions();

					Variable formalVar = formals[i].toSymbolicVariable();

					if (assignFormals) {
						for (SymbolicExpression s : temp.getExecutionExpressions()) {
							temp = temp.lub(
									interprocedural.getAnalysis().assign(
											arrInitialized,
											formalVar,
											s,
											context, call))
									.forgetIdentifiers(newArr.getMetaVariables(), call);
						}
						pars.set(formals.length - 1, new ExpressionSet(formalVar));
					} else {
						temp = temp.lub(arrInitialized);
						// call.getMetaVariables().addAll(newArr.getMetaVariables());
						pars.set(formals.length - 1, arrayRefs);
					}

					boxingUnboxingNeeded = true;
				}
			} else {
				for (SymbolicExpression exp : parameters[i]) {
					Type formalType = formals[i].getStaticType();
					Variable formalVar = formals[i].toSymbolicVariable();
					Type actualType = exp.getStaticType();
					if (!formalType.isUntyped() && actualType.canBeAssignedTo(formalType)
							&& !formalType.isReferenceType()
							&& !actualType.equals(formalType)) {
						// type-conv
						Constant typeConv = new Constant(
								new TypeTokenType(Collections.singleton(formalType)),
								formalType,
								call.getLocation());
						BinaryExpression castExpression = new BinaryExpression(
								formalType,
								exp,
								typeConv,
								TypeConv.INSTANCE,
								call.getLocation());

						if (assignFormals)
							temp = temp.lub(
									interprocedural.getAnalysis().assign(prepared, formalVar, castExpression, context,
											call));
						else
							temp = temp.lub(prepared);

						Set<SymbolicExpression> set = new HashSet<>(pars.get(i).elements());
						set.remove(exp);
						set.add(castExpression);
						pars.set(i, new ExpressionSet(set));
						boxingUnboxingNeeded = true;
					} else if (JavaClassType.isWrapperOf(formalType, actualType)
							|| JavaClassType.boxesTo(formalType, actualType)) {
						// boxing (into the wrapper class, then widened to the
						// formal type, e.g., a char passed as an Object)
						JavaReferenceType boxed = JavaClassType.isWrapperOf(formalType, actualType)
								? (JavaReferenceType) formalType
								: new JavaReferenceType(JavaClassType.getWrappedType(actualType));
						JavaNewObj wrap = new JavaNewObj(
								call.getCFG(),
								call.getLocation(),
								boxed,
								new Expression[] { call.getSubExpressions()[i] });
						// the synthetic object creation is not part of the cfg:
						// it is attached to the call, so that the errors it
						// raises are attributed to the statement containing it
						wrap.setParentStatement(call);
						AnalysisState<A> wrapState = wrap.forwardSemantics(prepared, interprocedural, expressions);
						if (assignFormals) {
							for (SymbolicExpression wrapExp : wrapState.getExecutionExpressions())
								temp = temp.lub(
										interprocedural.getAnalysis().assign(
												wrapState,
												formalVar,
												wrapExp,
												context, call)
												.forgetIdentifiers(wrap.getMetaVariables(), call));
						} else {
							temp = temp.lub(wrapState);
							// call.getMetaVariables().addAll(wrap.getMetaVariables());
						}

						Set<SymbolicExpression> set = new HashSet<>(pars.get(i).elements());
						set.remove(exp);
						set.addAll(wrapState.getExecutionExpressions().elements());
						pars.set(i, new ExpressionSet(set));
						boxingUnboxingNeeded = true;
					} else if (JavaClassType.isWrapperOf(actualType, formalType)) {
						// unboxing
						GlobalVariable var = new GlobalVariable(Untyped.INSTANCE, "value", call.getLocation());
						HeapDereference derefRight = new HeapDereference(
								actualType.asReferenceType().getInnerType(), exp, call.getLocation());
						AccessChild rightExpr = new AccessChild(formalType, derefRight, var,
								call.getLocation());

						// unboxing null raises NullPointerException (JLS
						// 5.1.8), raised by the call
						JavaExceptions.Raising<A, D> raising = new JavaExceptions.Raising<>(interprocedural, call,
								Collections.emptySet());
						AnalysisState<A> nonNull = raising.raiseIfNull(exp, prepared);
						if (assignFormals && !nonNull.getExecutionState().isBottom())
							nonNull = interprocedural.getAnalysis().assign(nonNull, formalVar, rightExpr, context,
									call);
						temp = temp.lub(raising.moveFrom(nonNull));

						Set<SymbolicExpression> set = new HashSet<>(pars.get(i).elements());
						set.remove(exp);
						set.add(rightExpr);
						pars.set(i, new ExpressionSet(set));
						boxingUnboxingNeeded = true;
					} else {
						if (assignFormals)
							temp = temp.lub(
									interprocedural.getAnalysis().assign(
											prepared,
											formalVar,
											exp,
											context, call));
						else
							temp = temp.lub(prepared);
					}
				}
			}
			prepared = temp;
		}

		// we remove expressions from the stack
		prepared = prepared.withExecutionExpressions(new ExpressionSet());
		return Pair.of(prepared,
				boxingUnboxingNeeded ? pars.toArray(new ExpressionSet[0]) : parameters);
	}

}
