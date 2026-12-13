package it.unive.jlisa.springed.security.p1.util;

import it.unive.jlisa.frontend.ParsingEnvironment;
import it.unive.jlisa.frontend.visitors.expression.QualifiedNameVisitor;
import it.unive.jlisa.frontend.visitors.scope.UnitScope;
import it.unive.jlisa.program.cfg.statement.JavaAssignment;
import it.unive.jlisa.program.cfg.statement.global.JavaAccessGlobal;
import it.unive.jlisa.program.cfg.statement.literal.JavaStringLiteral;
import it.unive.jlisa.springed.exceptions.UnsupportedChainElementException;
import it.unive.lisa.program.cfg.CFG;
import it.unive.lisa.program.cfg.statement.Expression;
import it.unive.lisa.program.cfg.statement.Statement;
import it.unive.lisa.program.cfg.statement.VariableRef;
import java.util.ArrayList;
import java.util.List;
import org.eclipse.jdt.core.dom.AST;
import org.eclipse.jdt.core.dom.ArrayCreation;
import org.eclipse.jdt.core.dom.ArrayInitializer;
import org.eclipse.jdt.core.dom.Name;
import org.eclipse.jdt.core.dom.QualifiedName;
import org.eclipse.jdt.core.dom.SimpleName;
import org.eclipse.jdt.core.dom.StringLiteral;

public class ValueResolver {

	private final ParsingEnvironment environment;
	private final UnitScope scope;
	private final AST ast;

	public ValueResolver(
			ParsingEnvironment environment) {
		this.environment = environment;
		this.scope = UnitScope.init(environment, environment.astUnit());
		this.ast = environment.astUnit().getAST();
	}

	public List<String> read(
			Expression[] arguments,
			CFG method) {
		List<String> values = new ArrayList<>();

		for (Expression argument : arguments) {
			switch (argument) {
			case JavaStringLiteral stringLiteral -> values.add(stringLiteral.getValue());
			case VariableRef ref -> values.add(getAssignedString(ref, method));
			case JavaAccessGlobal global -> values.addAll(getGlobalStrings(global));
			default -> throw new UnsupportedChainElementException("Unsupported string argument", argument.toString());
			}
		}
		return values;
	}

	private static String getAssignedString(
			VariableRef ref,
			CFG method) {
		String refName = ref.getIdentifier().getName();

		for (Statement node : method.getNodes()) {
			if (node instanceof JavaAssignment assignment
					&& assignment.getLeft() instanceof VariableRef target
					&& target.getName().equals(refName)) {
				if (assignment.getRight() instanceof JavaStringLiteral literal)
					return literal.getValue();

				throw new UnsupportedChainElementException("Unsupported variable value", refName);
			}
		}

		throw new UnsupportedChainElementException("No assignment found for variable", refName);
	}

	private List<String> getGlobalStrings(
			JavaAccessGlobal global) {
		String unitName = global.getContainer().getName();
		String fieldName = global.getTarget().getName();

		Name unit = ast.newName(unitName);
		SimpleName field = ast.newSimpleName(fieldName);
		QualifiedName qualifiedField = ast.newQualifiedName(unit, field);

		QualifiedNameVisitor visitor = new QualifiedNameVisitor(environment, scope);
		org.eclipse.jdt.core.dom.Expression initializer = environment.parserContext().evaluate(qualifiedField,
				visitor);

		return switch (initializer) {
		case StringLiteral literal -> List.of(literal.getLiteralValue());
		case ArrayInitializer array -> stringsOf(array, global);
		case ArrayCreation creation when creation.getInitializer() != null -> stringsOf(creation.getInitializer(),
				global);
		case null, default -> throw new UnsupportedChainElementException("Unsupported field value", global.toString());
		};
	}

	private static List<String> stringsOf(
			ArrayInitializer array,
			JavaAccessGlobal global) {
		List<String> values = new ArrayList<>();
		for (Object element : array.expressions()) {
			if (!(element instanceof StringLiteral literal))
				throw new UnsupportedChainElementException("Unsupported field value", global.toString());
			values.add(literal.getLiteralValue());
		}
		return values;
	}
}
