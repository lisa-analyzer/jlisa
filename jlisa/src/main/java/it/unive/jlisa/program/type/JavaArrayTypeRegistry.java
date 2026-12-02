package it.unive.jlisa.program.type;

import it.unive.lisa.type.Type;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.apache.commons.lang3.tuple.Pair;

/**
 * The registry of the {@link JavaArrayType}s created up to now, kept apart from
 * {@link JavaArrayType} so that it can be cleared (e.g., when a new program is
 * parsed) without initializing {@link JavaArrayType}, whose predefined types
 * (e.g., {@link JavaArrayType#STRING_ARRAY}) refer to class types that might
 * not exist yet.
 */
public final class JavaArrayTypeRegistry {

	/**
	 * The array types, by their element type and dimensions.
	 */
	static final Map<Pair<Type, Integer>, JavaArrayType> TYPES = new HashMap<>();

	/**
	 * The predefined array types, that are never cleared.
	 */
	static final List<JavaArrayType> PREDEFINED = new ArrayList<>();

	private JavaArrayTypeRegistry() {
	}

	/**
	 * Clears the array types created up to now, except for the predefined ones,
	 * so that the array types of a program analyzed before (in the same
	 * execution) are not among the ones of the next one (see
	 * {@link JavaArrayType#all()}).
	 */
	public static void clear() {
		TYPES.clear();
		for (JavaArrayType array : PREDEFINED)
			TYPES.put(array.key(), array);
	}
}
