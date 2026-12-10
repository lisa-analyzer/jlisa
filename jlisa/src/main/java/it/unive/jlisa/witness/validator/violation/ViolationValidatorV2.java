package it.unive.jlisa.witness.validator.violation;

import com.sun.jdi.VirtualMachine;
import it.unive.jlisa.witness.validator.RunSummary;
import it.unive.jlisa.witness.validator.ValidationException;
import it.unive.jlisa.witness.validator.model.*;
import it.unive.jlisa.witness.validator.search.InputSearch;
import it.unive.jlisa.witness.validator.violation.EventLoop.ValidationResult;
import it.unive.lisa.witness.v2.ViolationWitness;
import it.unive.lisa.witness.v2.violation.Action;
import it.unive.lisa.witness.v2.violation.Segment;
import it.unive.lisa.witness.v2.violation.Waypoint;
import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Orchestrates violation witness validation using the JDI runtime-steering
 * approach.
 * <h3>High-level flow</h3>
 * <ol>
 * <li>Locate Java sources in the benchmark directory</li>
 * <li>Compile them with {@code --release 8 -g} via
 * {@link JdiLauncher#compileIfNeeded} (no shell invocation)</li>
 * <li>Find the main class (the class with a {@code public static void main}
 * method)</li>
 * <li>Launch the target JVM under JDI with {@link JdiLauncher#launch}</li>
 * <li>Run the {@link EventLoop}, which steers execution according to the
 * {@link ViolationPlan} extracted from the witness</li>
 * <li>Map the {@link ValidationResult} to a BenchExec verdict string and print
 * to stdout</li>
 * </ol>
 */
public final class ViolationValidatorV2 {

	private static final String VERDICT_CORRECT = "Witness Correct";
	private static final String VERDICT_SPURIOUS = "Witness Spurious";
	private static final String VERDICT_ERROR = "Tool Error";
	private static final String VERDICT_UNKNOWN = "Could not validate";

	/**
	 * Time for the first run and the input search together, out of BenchExec's
	 * 90 s; the rest is left for compiling, starting and stopping.
	 */
	private static final long TIME_BUDGET_MILLIS = 75_000;

	/**
	 * The number of times the program is run again when its JVM disconnects
	 * before a verdict, without ending as programs do.
	 */
	private static final int MAX_DISCONNECTED_RETRIES = 2;

	private ViolationValidatorV2() {
	}

	/**
	 * Validates the violation witness and prints the verdict to {@code stdout}.
	 *
	 * @param model         the parsed witness model
	 * @param property      the property the witness is validated against
	 * @param benchmarkFile directory containing the benchmark Java sources /
	 *                          classes
	 * @param java8Exec     path to the Java 8 executable, or {@code null} to
	 *                          use {@code PATH}
	 * @param task          the sources of the task and where to compile them
	 * @param inputSearch   whether to search for values of the nondet calls the
	 *                          witness does not fix, when the first run does
	 *                          not reach the violation
	 * 
	 * @throws ValidationException propagated to {@code Main}, which maps it to
	 *                                 {@code Tool Error}
	 */
	public static void validate(
			ViolationWitness model,
			Property property,
			TaskSources task,
			String java8Exec,
			boolean inputSearch)
			throws ValidationException {

		long start = System.currentTimeMillis();

		ViolationPlan plan = generateViolationPlan(model, task.inputs());

		ValidatorLogger.plan("Plan: {}", plan);
		for (var ix : plan.interceptions()) {
			ValidatorLogger.plan("  Interception: {}", ix);
		}
		for (var bd : plan.branchDecisions()) {
			ValidatorLogger.plan("  BranchDecision: {}", bd);
		}
		for (var ap : plan.avoidPoints()) {
			ValidatorLogger.plan("  AvoidPoint: {}", ap);
		}
		for (var tp : plan.targetPoints()) {
			ValidatorLogger.plan("  TargetPoint: {}", tp);
		}

		if (plan.isEmpty()) {
			RunSummary.count("plan.empty");
			ValidatorLogger.warn("[VALIDATE] No segments in witness — cannot steer execution");
			// printVerdict(VERDICT_UNKNOWN);
			// return;
		}

		// Compile if needed (including any extra sources such as Verifier.java
		// from common/)
		List<File> extraSources = task.inputs();
		JdiLauncher.compileIfNeeded(task.benchmark(), task.classesDir(), null, extraSources);

		// Build classpath
		String classpath = buildClasspath(task.classesDir());

		// Find the main class
		String mainClass = findMainClass(task.benchmark());
		ValidatorLogger.jdi("Main class: {}", mainClass);
		// Without its classes the program does not start, and its end would
		// be taken for a run without the violation
		if (!new File(task.classesDir(), mainClass.replace('.', File.separatorChar) + ".class").isFile()) {
			throw new ValidationException("The main class " + mainClass + " is not compiled in "
					+ task.classesDir().getAbsolutePath());
		}

		// The witness values (each run passes them again from the first)
		List<Interception> witnessValues = plan.interceptions();

		// Launch the target JVM and run the event loop: a target JVM that
		// disconnects without ending as programs do (e.g., it could not
		// start, or it was killed, as it might happen on loaded machines) says
		// nothing about the witness, and the program is run again
		Map<String, Integer> counts = RunSummary.counts();
		EventLoop loop;
		ValidationResult result;
		int retries = 0;
		while (true) {
			VirtualMachine vm = JdiLauncher.launch(mainClass, classpath, java8Exec);
			loop = new EventLoop(vm, plan, property, new WitnessLocations(extraSources));
			result = loop.run();
			if (!loop.disconnected() || retries >= MAX_DISCONNECTED_RETRIES
					|| System.currentTimeMillis() >= start + TIME_BUDGET_MILLIS)
				break;
			retries++;
			ValidatorLogger.warn("[VALIDATE] Target JVM disconnected before a verdict, running it again");
			RunSummary.restoreCounts(counts);
			RunSummary.set("jvm.retries", retries);
		}

		// No violation, but the run chose values of its own for calls the
		// witness says nothing
		// about: look for values of those calls that do violate the property
		// where the witness says.
		if (inputSearch && (result == ValidationResult.UNKNOWN || result == ValidationResult.ERROR)
				&& loop.freeNondetCalls() > 0 && !loop.witnessValueNotApplied() && plan.skippedSteps() == 0) {
			result = searchInputs(mainClass, classpath, java8Exec, extraSources, property, plan, witnessValues,
					start + TIME_BUDGET_MILLIS, result);
		}

		// Map result to BenchExec verdict
		String verdict = switch (result) {
		case CORRECT -> VERDICT_CORRECT;
		case SPURIOUS -> VERDICT_SPURIOUS;
		case UNKNOWN -> VERDICT_UNKNOWN;
		case ERROR -> VERDICT_ERROR;
		};

		ValidatorLogger.result(verdict);
		RunSummary.print(result.name().toLowerCase());
		printVerdict(verdict);
	}

	/**
	 * Returns the plan of the witness. The segments are passed in order:
	 * <ul>
	 * <li>a {@code function_return} waypoint on a {@code Verifier.nondet*()}
	 * call becomes an {@link Interception}: the call returns the value of the
	 * constraint (a constraint that fixes no single value lets the call run
	 * freely, but still passes the waypoint);</li>
	 * <li>a {@code target} becomes a {@link TargetPoint}, where the violation
	 * must happen;</li>
	 * <li>a {@code branching} becomes a {@link BranchDecision};</li>
	 * <li>a {@code function_enter} says nothing more than the next
	 * waypoints;</li>
	 * <li>waypoints to avoid, cycles, assumptions and {@code function_return}
	 * waypoints on other calls cannot be followed: they are counted as skipped
	 * steps, and a run without the violation then says nothing about the
	 * witness unless the witness fixed every nondet call.</li>
	 * </ul>
	 * The files named by the locations of the witness are the input files of
	 * the task with the hashes the metadata of the witness give for them (see
	 * {@link WitnessFiles}), whatever their paths.
	 *
	 * @param model  the witness
	 * @param inputs the input files and directories of the task, where the
	 *                   files of the witness are looked for
	 */
	static ViolationPlan generateViolationPlan(
			ViolationWitness model,
			List<File> inputs) {
		List<Interception> interceptions = new ArrayList<>();
		List<BranchDecision> branchDecisions = new ArrayList<>();
		List<AvoidPoint> avoidPoints = new ArrayList<>();
		List<TargetPoint> targetPoints = new ArrayList<>();
		int skipped = 0;
		// the files of the witness are the input files with the same hashes
		WitnessFiles files = WitnessFiles.of(model.getSequence().getMetadata().getTask().getInputFileHashes(),
				inputs);

		for (Segment segment : model.getSequence().getSegments()) {
			for (Waypoint wpt : segment.getWaypoints()) {
				it.unive.lisa.witness.v2.Location at = wpt.getLocation();
				String file = files.resolve(at.getFileName());
				if (wpt.getAction() != Action.FOLLOW) {
					skipped++;
					ValidatorLogger.plan("  Skipped ({} waypoint): {}", wpt.getAction(), wpt);
					continue;
				}
				switch (wpt.getType()) {
				case TARGET -> targetPoints.add(new TargetPoint(file, at.getLine()));
				case FUNCTION_RETURN -> {
					if (WitnessLocations.nondetCallAt(inputs, file, at.getLine()) == Boolean.FALSE) {
						skipped++;
						ValidatorLogger.plan("  Skipped (not a nondet call): {}", wpt);
						continue;
					}
					String constraint = wpt.getConstraint().getValue();
					Object value = ReturnConstraint.value(constraint);
					if (value == null) {
						RunSummary.count("plan.values-not-single");
					}
					interceptions.add(new Interception(file, at.getLine(), at.getColumn(), value,
							constraint));
				}
				case BRANCHING -> branchDecisions.add(new BranchDecision(file, at.getLine(),
						Boolean.parseBoolean(wpt.getConstraint().getValue())));
				case FUNCTION_ENTER -> {
					// nothing to steer
				}
				case ASSUMPTION -> {
					skipped++;
					ValidatorLogger.plan("  Skipped (assumption): {}", wpt);
				}
				}
			}
		}
		RunSummary.add("plan.skipped", skipped);

		return new ViolationPlan(
				interceptions,
				branchDecisions,
				avoidPoints,
				targetPoints,
				skipped);
	}

	// ------------------------------------------------------------------
	// private helpers
	// ------------------------------------------------------------------

	/**
	 * Runs the input search; returns CORRECT if it finds a violation, else the
	 * result it was given.
	 */
	private static ValidationResult searchInputs(
			String mainClass,
			String classpath,
			String java8Exec,
			List<File> sourceDirs,
			Property property,
			ViolationPlan plan,
			List<Interception> witnessValues,
			long deadline,
			ValidationResult otherwise)
			throws ValidationException {
		Optional<InputSearch.Found> found;
		try {
			found = new InputSearch(mainClass, classpath, java8Exec, sourceDirs, property,
					plan.targetPoints(), witnessValues).search(deadline);
		} catch (IOException e) {
			ValidatorLogger.warn("[SEARCH] cannot read the sources: {}", e.getMessage());
			return otherwise;
		}
		if (found.isEmpty()) {
			return otherwise;
		}
		InputSearch.Found f = found.get();
		ValidatorLogger.result("Input search: {} in run {}, values {}", f.detail(), f.runs(), f.values());
		RunSummary.reason("search-violation", f.detail() + " with values of the calls the witness does not fix "
				+ f.values() + " (search run " + f.runs() + ")");
		return ValidationResult.CORRECT;
	}

	/**
	 * Builds the classpath string for the target JVM by collecting all
	 * directories that contain {@code .class} files under {@code benchmarkDir}.
	 */
	static String buildClasspath(
			File benchmarkDir) {
		// Include the benchmark directory and any immediate subdirectories with
		// classes
		StringBuilder cp = new StringBuilder(benchmarkDir.getAbsolutePath());
		File[] subdirs = benchmarkDir.listFiles(File::isDirectory);
		if (subdirs != null) {
			for (File sub : subdirs) {
				File[] classes = sub.listFiles((
						d,
						n) -> n.endsWith(".class"));
				if (classes != null && classes.length > 0) {
					cp.append(File.pathSeparator).append(sub.getAbsolutePath());
				}
			}
		}
		return cp.toString();
	}

	/**
	 * Finds the fully-qualified name of the class declaring
	 * {@code public static void main(String[])}.
	 * <p>
	 * Strategy:
	 * <ol>
	 * <li>Look for a file named {@code Main.java} (most common in SV-COMP)</li>
	 * <li>Scan all {@code .java} files for a {@code public static void main}
	 * method</li>
	 * </ol>
	 */
	static String findMainClass(
			File benchmarkDir)
			throws ValidationException {
		try {
			// Prefer Main.java
			File mainFile = new File(benchmarkDir, "Main.java");
			if (mainFile.exists()) {
				return extractClassName(mainFile);
			}

			// Scan all .java files
			File[] sources = benchmarkDir.listFiles((
					dir,
					name) -> name.endsWith(".java"));
			if (sources == null || sources.length == 0) {
				throw new ValidationException("No Java sources found in " + benchmarkDir.getAbsolutePath());
			}

			for (File src : sources) {
				String content = Files.readString(src.toPath());
				if (content.contains("public static void main")) {
					return extractClassName(src);
				}
			}

			// Last resort: use the first .java file's class name
			return extractClassName(sources[0]);

		} catch (IOException e) {
			throw new ValidationException("Error reading benchmark sources: " + e.getMessage(), e);
		}
	}

	/**
	 * Extracts the fully-qualified class name from a Java source file by
	 * reading the {@code package} declaration and the file name.
	 */
	private static String extractClassName(
			File javaFile)
			throws IOException {
		String content = Files.readString(javaFile.toPath());
		String simpleName = javaFile.getName().replace(".java", "");

		// Find package declaration
		for (String line : content.split("\\r?\\n")) {
			String trimmed = line.trim();
			if (trimmed.startsWith("package ") && trimmed.endsWith(";")) {
				String pkg = trimmed.substring(8, trimmed.length() - 1).trim();
				return pkg + "." + simpleName;
			}
		}

		return simpleName; // default package
	}

	/**
	 * Writes the verdict to {@code stdout} (the only channel BenchExec reads).
	 */
	private static void printVerdict(
			String verdict) {
		// a violation witness that is confirmed shows that the property is
		// violated
		if (verdict.equals(VERDICT_CORRECT))
			RunSummary.printVerdict(verdict, "FALSE");
		else
			RunSummary.printVerdict(verdict);
	}
}
