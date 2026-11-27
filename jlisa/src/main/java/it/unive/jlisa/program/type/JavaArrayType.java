package it.unive.jlisa.program.type;

import it.unive.lisa.analysis.AbstractDomain;
import it.unive.lisa.analysis.AbstractLattice;
import it.unive.lisa.analysis.Analysis;
import it.unive.lisa.analysis.AnalysisState;
import it.unive.lisa.analysis.SemanticException;
import it.unive.lisa.analysis.StatementStore;
import it.unive.lisa.interprocedural.InterproceduralAnalysis;
import it.unive.lisa.interprocedural.ScopeId;
import it.unive.lisa.lattices.ExpressionSet;
import it.unive.lisa.program.cfg.CFG;
import it.unive.lisa.program.cfg.CodeLocation;
import it.unive.lisa.program.cfg.statement.DefaultParamInitialization;
import it.unive.lisa.program.cfg.statement.Expression;
import it.unive.lisa.program.cfg.statement.literal.NullLiteral;
import it.unive.lisa.symbolic.SymbolicExpression;
import it.unive.lisa.symbolic.heap.AccessChild;
import it.unive.lisa.symbolic.heap.HeapReference;
import it.unive.lisa.symbolic.heap.MemoryAllocation;
import it.unive.lisa.symbolic.value.BinaryExpression;
import it.unive.lisa.symbolic.value.Constant;
import it.unive.lisa.symbolic.value.GlobalVariable;
import it.unive.lisa.symbolic.value.PushFromConstraints;
import it.unive.lisa.symbolic.value.Variable;
import it.unive.lisa.symbolic.value.operator.binary.ComparisonLe;
import it.unive.lisa.type.Type;
import it.unive.lisa.type.TypeSystem;
import it.unive.lisa.type.Untyped;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.apache.commons.lang3.tuple.Pair;

/**
 * A type representing an array defined in an Java program. ArrayTypes are
 * instances of {@link it.unive.lisa.type.ArrayType}, have a {@link Type} and a
 * dimension. To ensure uniqueness of ArrayType objects,
 * {@link #lookup(Type, int)} must be used to retrieve existing instances (or
 * automatically create one if no matching instance exists).
 */
public final class JavaArrayType implements it.unive.lisa.type.ArrayType {

	private static final Map<Pair<Type, Integer>, JavaArrayType> types = JavaArrayTypeRegistry.TYPES;

	/**
	 * byte[]*
	 */
	public static JavaReferenceType BYTE_ARRAY = new JavaReferenceType(JavaArrayType.lookup(JavaByteType.INSTANCE, 1));

	/**
	 * char[]*
	 */
	public static JavaReferenceType CHAR_ARRAY = new JavaReferenceType(JavaArrayType.lookup(JavaCharType.INSTANCE, 1));

	/**
	 * Object*[]*
	 */
	public static JavaReferenceType OBJECT_ARRAY = new JavaReferenceType(
			JavaArrayType.lookup(new JavaReferenceType(JavaClassType.getObjectType()), 1));

	/**
	 * String*[]*
	 */
	public static JavaReferenceType STRING_ARRAY = new JavaReferenceType(
			JavaArrayType.lookup(new JavaReferenceType(JavaStringType.getStringType()), 1));

	/**
	 * Class*[]*
	 */
	public static JavaReferenceType CLASS_ARRAY = new JavaReferenceType(JavaArrayType.lookup(
			new JavaReferenceType(JavaClassType.getClassMetaType()), 1));

	/**
	 * Method*[]*
	 */
	public static JavaReferenceType METHOD_ARRAY = new JavaReferenceType(JavaArrayType.lookup(
			new JavaReferenceType(JavaClassType.getMethodType()), 1));

	static {
		// the predefined array types are kept when the registry is cleared
		for (JavaReferenceType predefined : List.of(BYTE_ARRAY, CHAR_ARRAY, OBJECT_ARRAY, STRING_ARRAY, CLASS_ARRAY,
				METHOD_ARRAY))
			JavaArrayTypeRegistry.PREDEFINED.add((JavaArrayType) predefined.getInnerType());
	}

	/**
	 * Clears the cache of {@link JavaArrayType}s created up to now, except for
	 * the predefined ones (see {@link JavaArrayTypeRegistry#clear()}).
	 */
	public static void clearAll() {
		JavaArrayTypeRegistry.clear();
	}

	// the key of this type in the registry
	Pair<Type, Integer> key() {
		return Pair.of(base, dimensions);
	}

	/**
	 * Yields all the {@link JavaArrayType}s defined up to now.
	 *
	 * @return the collection of all the array types
	 */
	public static Collection<JavaArrayType> all() {
		return types.values();
	}

	/**
	 * Yields a unique instance (either an existing one or a fresh one) of
	 * {@link JavaArrayType} representing an array with the given {@code base}
	 * type and the given {@code dimensions}. As in Java, an array with more
	 * than one dimension is an array of references to arrays with one dimension
	 * less (e.g., {@code int[][]} is an array of references to {@code int[]}):
	 * the instance is always the one of an array with a single dimension, whose
	 * elements are references to the arrays of the other dimensions, so that
	 * the same array type has a single representation however it is built
	 * (e.g., {@code int[][]}, {@code int[] a[]} or {@code int a[][]}).
	 *
	 * @param base       the base type of the array
	 * @param dimensions the number of dimensions of this array
	 *
	 * @return the unique instance of {@link JavaArrayType} representing the
	 *             class with the given name
	 */
	public static JavaArrayType lookup(
			Type base,
			int dimensions) {
		// arrays are always referenced, also as elements of other arrays
		Type element = base instanceof JavaArrayType ? new JavaReferenceType(base) : base;
		if (dimensions > 1)
			return lookup(new JavaReferenceType(lookup(element, dimensions - 1)), 1);
		return types.computeIfAbsent(Pair.of(element, dimensions), x -> new JavaArrayType(element, dimensions));
	}

	private final Type base;

	private final int dimensions;

	private JavaArrayType(
			Type base,
			int dimensions) {
		this.base = base;
		if (dimensions < 0)
			throw new IllegalArgumentException("Cannot create an array type with negative dimensions");
		this.dimensions = dimensions;
	}

	@Override
	public final boolean canBeAssignedTo(
			Type other) {
		if (other instanceof JavaArrayType)
			return getInnerType().canBeAssignedTo(other.asArrayType().getInnerType());
		return other.equals(JavaClassType.getObjectType());
	}

	@Override
	public Type commonSupertype(
			Type other) {
		if (canBeAssignedTo(other))
			return other;

		if (other.canBeAssignedTo(this))
			return this;

		if (other.isNullType())
			return this;

		if (!other.isArrayType())
			return Untyped.INSTANCE;

		// TODO not sure about this
		return getInnerType().commonSupertype(other.asArrayType().getInnerType());
	}

	@Override
	public String toString() {
		return getBaseType() + "[]".repeat(getDimensions());
	}

	@Override
	public int hashCode() {
		final int prime = 31;
		int result = 1;
		result = prime * result + ((base == null) ? 0 : base.hashCode());
		result = prime * result + dimensions;
		return result;
	}

	@Override
	public boolean equals(
			Object obj) {
		if (this == obj)
			return true;
		if (obj == null)
			return false;
		if (getClass() != obj.getClass())
			return false;
		JavaArrayType other = (JavaArrayType) obj;
		if (base == null) {
			if (other.base != null)
				return false;
		} else if (!base.equals(other.base))
			return false;
		if (dimensions != other.dimensions)
			return false;
		return true;
	}

	@Override
	public Type getInnerType() {
		if (dimensions <= 1)
			return base;
		return lookup(base, dimensions - 1);
	}

	/**
	 * {@inheritDoc}<br>
	 * <br>
	 * The base type of an array whose elements are references to arrays is the
	 * one of the referenced arrays (e.g., {@code int} for {@code int[][]}).
	 */
	@Override
	public Type getBaseType() {
		JavaArrayType nested = nested();
		return nested == null ? base : nested.getBaseType();
	}

	/**
	 * {@inheritDoc}<br>
	 * <br>
	 * The dimensions of an array whose elements are references to arrays
	 * include the ones of the referenced arrays (e.g., two for
	 * {@code int[][]}).
	 */
	@Override
	public int getDimensions() {
		JavaArrayType nested = nested();
		return nested == null ? dimensions : dimensions + nested.getDimensions();
	}

	/**
	 * Yields the type of the arrays referenced by the elements of this array,
	 * or {@code null} if the elements are not references to arrays.
	 */
	private JavaArrayType nested() {
		if (base instanceof JavaReferenceType ref && ref.getInnerType() instanceof JavaArrayType inner)
			return inner;
		return null;
	}

	@Override
	public Set<Type> allInstances(
			TypeSystem types) {
		// arrays are covariant in the type of their elements: an array is an
		// instance of this one if its elements are instances of the elements
		// of this one (e.g., a String[] is an Object[], while an int[] is not
		// a long[])
		Set<Type> elements = getInnerType().allInstances(types);
		Set<Type> instances = new HashSet<>();
		instances.add(this);
		for (JavaArrayType other : new ArrayList<>(all()))
			if (elements.contains(other.getInnerType()))
				instances.add(other);
		return instances;
	}

	@Override
	public Expression defaultValue(
			CFG cfg,
			CodeLocation location) {
		return new NullLiteral(cfg, location);
	}

	@Override
	public Expression unknownValue(
			CFG cfg,
			CodeLocation location) {
		return new DefaultParamInitialization(cfg, location, this) {
			@Override
			public <A extends AbstractLattice<A>,
					D extends AbstractDomain<A>> AnalysisState<A> forwardSemantics(
							AnalysisState<A> entryState,
							InterproceduralAnalysis<A, D> interprocedural,
							StatementStore<A> expressions)
							throws SemanticException {
				Type type = getStaticType();
				MemoryAllocation alloc = new MemoryAllocation(type, getLocation(), false);
				Analysis<A, D> analysis = interprocedural.getAnalysis();
				ScopeId<A> context = interprocedural.getCurrentContext();
				AnalysisState<A> allocSt = analysis.smallStepSemantics(entryState, alloc, context, this);
				ExpressionSet allocExps = allocSt.getExecutionExpressions();

				AnalysisState<A> initSt = entryState.bottomExecution();
				for (SymbolicExpression allocExp : allocExps) {
					AccessChild len = new AccessChild(
							JavaIntType.INSTANCE,
							allocExp,
							new GlobalVariable(Untyped.INSTANCE, "length", getLocation()),
							getLocation());

					// TODO fix when we'll support multidimensional arrays
					// len > 0
					Constant zero = new Constant(JavaIntType.INSTANCE, 0, getLocation());
					Variable v = new Variable(JavaIntType.INSTANCE, "v", getLocation());
					BinaryExpression constraint = new BinaryExpression(Untyped.INSTANCE, zero, v, ComparisonLe.INSTANCE,
							location);

					initSt = initSt.lub(analysis.assign(allocSt, len,
							new PushFromConstraints(JavaIntType.INSTANCE, getLocation(), constraint), context, this));
				}

				AnalysisState<A> refSt = entryState.bottomExecution();
				for (SymbolicExpression loc : allocSt.getExecutionExpressions()) {
					JavaReferenceType t = new JavaReferenceType(loc.getStaticType());
					HeapReference ref = new HeapReference(t, loc, getLocation());
					AnalysisState<A> refSem = analysis.smallStepSemantics(initSt, ref, context, this);
					refSt = refSt.lub(refSem);
				}

				return refSt;
			}

			@Override
			public <A extends AbstractLattice<A>,
					D extends AbstractDomain<A>> AnalysisState<A> backwardSemantics(
							AnalysisState<A> exitState,
							InterproceduralAnalysis<A, D> interprocedural,
							StatementStore<A> expressions)
							throws SemanticException {
				// TODO implement this when backward analysis will be out of
				// beta
				throw new UnsupportedOperationException();
			}
		};
	}

	public static JavaReferenceType getStringArray() {
		return new JavaReferenceType(
				JavaArrayType.lookup(new JavaReferenceType(JavaStringType.getStringType()), 1));
	}

	public static JavaReferenceType getClassArray() {
		return new JavaReferenceType(
				JavaArrayType.lookup(new JavaReferenceType(JavaClassType.getClassMetaType()), 1));
	}

	public static JavaReferenceType getByteArray() {
		return new JavaReferenceType(JavaArrayType.lookup(JavaByteType.INSTANCE, 1));
	}
}
