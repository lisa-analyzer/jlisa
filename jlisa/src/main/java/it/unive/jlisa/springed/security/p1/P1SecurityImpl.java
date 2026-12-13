package it.unive.jlisa.springed.security.p1;

import it.unive.jlisa.frontend.ParserContext;
import it.unive.jlisa.frontend.ParsingEnvironment;
import it.unive.jlisa.program.cfg.expression.JavaUnresolvedCall;
import it.unive.jlisa.springed.exceptions.UnsupportedChainElementException;
import it.unive.jlisa.springed.security.p1.accesspolicy.AccessPolicy;
import it.unive.jlisa.springed.security.p1.accesspolicy.ChainEntry;
import it.unive.jlisa.springed.security.p1.util.Calls;
import it.unive.jlisa.springed.security.p1.util.ChainEntryBuilder;
import it.unive.jlisa.springed.security.p1.util.ValueResolver;
import it.unive.lisa.program.ClassUnit;
import it.unive.lisa.program.Unit;
import it.unive.lisa.program.annotations.Annotation;
import it.unive.lisa.program.annotations.AnnotationMember;
import it.unive.lisa.program.annotations.values.AnnotationValue;
import it.unive.lisa.program.annotations.values.IntAnnotationValue;
import it.unive.lisa.program.cfg.CFG;
import it.unive.lisa.program.cfg.CodeMember;
import it.unive.lisa.program.cfg.Parameter;
import it.unive.lisa.program.cfg.statement.Statement;
import it.unive.lisa.program.cfg.statement.VariableRef;
import it.unive.lisa.type.Type;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.List;

public class P1SecurityImpl implements P1Security {

	private static final String HTTP_SECURITY_TYPE = "org.springframework.security.config.annotation.web.builders.HttpSecurity*";
	private static final String SECURITY_FILTER_CHAIN_TYPE = "org.springframework.security.web.SecurityFilterChain*";
	private static final String BEAN_ANNOTATION = "Bean";
	private static final String ORDER_ANNOTATION = "Order";

	private final ParserContext parserContext;
	private final ParsingEnvironment environment;

	public P1SecurityImpl(
			ParserContext parserContext,
			ParsingEnvironment environment) {
		this.parserContext = parserContext;
		this.environment = environment;
	}

	@Override
	public AccessPolicy p1(
			Unit[] p) {
		List<CFG> chainMethods = this.getSecurityFilterChainMethods(p);
		AccessPolicy policy = buildAccessPolicy(chainMethods);

		return policy;
	}

	private AccessPolicy buildAccessPolicy(
			List<CFG> chainMethods) {
		AccessPolicy accessPolicy = new AccessPolicy();
		if (chainMethods.isEmpty())
			return accessPolicy;

		ValueResolver valueResolver = new ValueResolver(environment);

		int position = 1;
		for (CFG method : chainMethods) {
			ChainEntry entry;

			try {
				String httpSecurityParameterName = getHttpSecurityParameterName(method);
				VariableRef httpSecurityRef = findHttpSecurityRef(method, httpSecurityParameterName);
				entry = new ChainEntryBuilder(position, method, valueResolver).build(httpSecurityRef);

			} catch (UnsupportedChainElementException e) {
				parserContext.addException(e);
				entry = new ChainEntry(position, method.getDescriptor());
			}

			accessPolicy.insert(entry);
			position++;
		}
		return accessPolicy;
	}

	private String getHttpSecurityParameterName(
			CFG method) {

		Parameter[] methodParameters = method.getDescriptor().getFormals();
		for (Parameter param : methodParameters) {
			String parameterType = param.getStaticType().toString();

			if (parameterType.equals(HTTP_SECURITY_TYPE)) {
				return param.getName();
			}
		}

		throw new UnsupportedChainElementException("No HttpSecurity parameter", method.getDescriptor().getName());
	}

	private VariableRef findHttpSecurityRef(
			CFG method,
			String variableName) {
		for (Statement statement : method.getNodes()) {
			List<JavaUnresolvedCall> statementCalls = Calls.callChainOf(statement);
			if (!statementCalls.isEmpty()
					&& Calls.receiverOf(statementCalls.getFirst()) instanceof VariableRef ref
					&& ref.getName().equals(variableName))
				return ref;
		}

		throw new UnsupportedChainElementException("HttpSecurity parameter is not a call receiver",
				method.getDescriptor().getName());
	}

	private List<CFG> getSecurityFilterChainMethods(
			Unit[] units) {
		List<CFG> methods = new ArrayList<>();

		for (Unit unit : units) {
			if (!(unit instanceof ClassUnit classUnit))
				continue;

			for (CodeMember codeMember : classUnit.getInstanceCodeMembers(false)) {
				if (codeMember instanceof CFG cfg && isAnnotatedAsBean(cfg) && returnsSecurityFilterChain(cfg)) {
					reportUnsupportedOrder(cfg);
					methods.add(cfg);
				}
			}
		}

		sortByOrder(methods);
		return methods;
	}

	private void sortByOrder(
			List<CFG> methods) {
		methods.sort(Comparator
				.comparingInt(this::orderOf)
				.thenComparing(m -> m.getDescriptor().getLocation()));
	}

	private int orderOf(
			CFG method) {
		if (getOrderValue(method) instanceof IntAnnotationValue intValue)
			return intValue.getInteger();

		return Integer.MAX_VALUE;
	}

	private boolean isAnnotatedAsBean(
			CFG method) {
		return method.getDescriptor().getAnnotationList().stream()
				.anyMatch(annotation -> annotation.getAnnotationName().equals(BEAN_ANNOTATION));
	}

	private boolean returnsSecurityFilterChain(
			CFG method) {
		Type type = method.getDescriptor().getReturnType();
		return type.toString().equals(SECURITY_FILTER_CHAIN_TYPE);
	}

	private AnnotationValue getOrderValue(
			CFG method) {
		Collection<Annotation> annotations = method.getDescriptor().getAnnotationList();

		for (Annotation annotation : annotations) {
			List<AnnotationMember> members = annotation.getAnnotationMembers();
			if (annotation.getAnnotationName().equals(ORDER_ANNOTATION) && !members.isEmpty())
				return members.getFirst().getValue();
		}

		return null;
	}

	private void reportUnsupportedOrder(
			CFG method) {
		AnnotationValue annotationValue = getOrderValue(method);

		if (annotationValue != null && !(annotationValue instanceof IntAnnotationValue))
			this.parserContext.addException(new UnsupportedChainElementException(
					"Unsupported value in @Order annotation on method: " + method.getDescriptor().getName(),
					annotationValue.toString()));
	}
}
