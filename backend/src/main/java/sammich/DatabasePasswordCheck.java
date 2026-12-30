package sammich;

import org.springframework.beans.factory.config.BeanPostProcessor;
import org.springframework.boot.jdbc.autoconfigure.DataSourceProperties;
import org.springframework.core.env.Environment;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

/**
 * Stops startup when the database password is missing or blank. Spring Boot would otherwise
 * use the unresolved placeholder as the password and fail later with a misleading error.
 * Hooking into {@link DataSourceProperties} runs the check before the first connection.
 */
@Component
class DatabasePasswordCheck implements BeanPostProcessor {

	static final String VARIABLE = "SAMMICH_DB_PASSWORD";

	private final Environment environment;

	DatabasePasswordCheck(Environment environment) {
		this.environment = environment;
	}

	@Override
	public Object postProcessBeforeInitialization(Object bean, String beanName) {
		if (bean instanceof DataSourceProperties && !StringUtils.hasText(this.environment.getProperty(VARIABLE))) {
			throw new MissingDatabasePasswordException();
		}
		return bean;
	}

}
