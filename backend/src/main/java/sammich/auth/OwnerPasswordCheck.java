package sammich.auth;

import org.springframework.beans.factory.config.BeanPostProcessor;
import org.springframework.boot.jdbc.autoconfigure.DataSourceProperties;
import org.springframework.core.env.ConfigurableEnvironment;
import org.springframework.stereotype.Component;

/**
 * Stops startup without a usable owner password. {@link OwnerPassword} would also do that, but only
 * after the database connection. Runs after the check of the database password, which is ordered.
 */
@Component
class OwnerPasswordCheck implements BeanPostProcessor {

	private final ConfigurableEnvironment environment;

	OwnerPasswordCheck(ConfigurableEnvironment environment) {
		this.environment = environment;
	}

	@Override
	public Object postProcessBeforeInitialization(Object bean, String beanName) {
		if (bean instanceof DataSourceProperties) {
			OwnerPassword.read(this.environment);
		}
		return bean;
	}

}
