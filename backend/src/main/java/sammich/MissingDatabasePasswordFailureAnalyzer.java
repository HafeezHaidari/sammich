package sammich;

import org.springframework.boot.diagnostics.AbstractFailureAnalyzer;
import org.springframework.boot.diagnostics.FailureAnalysis;

/** Prints a short startup error instead of a stack trace. Registered in META-INF/spring.factories. */
class MissingDatabasePasswordFailureAnalyzer extends AbstractFailureAnalyzer<MissingDatabasePasswordException> {

	@Override
	protected FailureAnalysis analyze(Throwable rootFailure, MissingDatabasePasswordException cause) {
		return new FailureAnalysis(cause.getMessage(),
				"Set " + DatabasePasswordCheck.VARIABLE + " to the PostgreSQL password. See .env.example.", cause);
	}

}
