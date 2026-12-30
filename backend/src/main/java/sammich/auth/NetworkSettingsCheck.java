package sammich.auth;

import org.springframework.beans.factory.config.BeanFactoryPostProcessor;
import org.springframework.beans.factory.config.ConfigurableListableBeanFactory;
import org.springframework.core.env.Environment;
import org.springframework.stereotype.Component;

/**
 * Stops startup when the public URL or the list of proxies is invalid. The beans that use them would
 * also do that, but only after the database connection. This runs before any other bean is created.
 */
@Component
class NetworkSettingsCheck implements BeanFactoryPostProcessor {

	@Override
	public void postProcessBeanFactory(ConfigurableListableBeanFactory beanFactory) {
		Environment environment = beanFactory.getBean(Environment.class);
		AllowedOrigins.publicOrigin(environment);
		TrustedProxies.read(environment);
	}

}
