package sammich.auth;

import org.springframework.boot.diagnostics.AbstractFailureAnalyzer;
import org.springframework.boot.diagnostics.FailureAnalysis;

/** Prints a short startup error instead of a stack trace. Registered in META-INF/spring.factories. */
class InvalidOwnerPasswordFailureAnalyzer extends AbstractFailureAnalyzer<InvalidOwnerPasswordException> {

	@Override
	protected FailureAnalysis analyze(Throwable rootFailure, InvalidOwnerPasswordException cause) {
		return new FailureAnalysis(cause.getMessage(),
				"Set " + OwnerPassword.VARIABLE + " to the password for the dashboard. See .env.example.", cause);
	}

}
