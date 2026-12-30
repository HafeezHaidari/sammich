package sammich.common;

import java.time.Clock;
import java.time.DateTimeException;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;

import org.springframework.boot.context.properties.source.InvalidConfigurationPropertyValueException;
import org.springframework.core.env.Environment;
import org.springframework.stereotype.Component;

/**
 * Decides which day an instant belongs to. The only place that uses the configured timezone.
 */
@Component
public class DayCalendar {

	private static final String VARIABLE = "SAMMICH_TIMEZONE";

	private static final String DEFAULT_TIMEZONE = "Europe/Berlin";

	private final ZoneId zone;

	private final Clock clock;

	DayCalendar(Environment environment, Clock clock) {
		this.zone = configuredZone(environment);
		this.clock = clock;
	}

	public LocalDate today() {
		return dayOf(this.clock.instant());
	}

	public LocalDate dayOf(Instant instant) {
		return LocalDate.ofInstant(instant, this.zone);
	}

	/**
	 * Reads a time without offset in the configured timezone. A time skipped by a clock change moves
	 * forward by the length of the gap. Of a repeated time, the first one counts.
	 */
	public Instant instantOf(LocalDateTime time) {
		return time.atZone(this.zone).toInstant();
	}

	/** Name of the configured timezone, for example "Europe/Berlin". */
	public String timezone() {
		return this.zone.getId();
	}

	/** Spring Boot reports the exception as a short startup error without a stack trace. */
	static ZoneId configuredZone(Environment environment) {
		String value = environment.getProperty(VARIABLE, DEFAULT_TIMEZONE);
		try {
			return ZoneId.of(value);
		}
		catch (DateTimeException ex) {
			throw new InvalidConfigurationPropertyValueException(VARIABLE, value,
					"The environment variable " + VARIABLE
							+ " must be a timezone such as Europe/Berlin. See .env.example.");
		}
	}

}
