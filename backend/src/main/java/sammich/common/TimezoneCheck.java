package sammich.common;

import org.springframework.beans.factory.config.BeanFactoryPostProcessor;
import org.springframework.beans.factory.config.ConfigurableListableBeanFactory;
import org.springframework.core.env.Environment;
import org.springframework.stereotype.Component;

/**
 * Stops startup when the timezone is invalid or blank. {@link DayCalendar} would also do that, but
 * only after the database connection. This runs before any other bean is created.
 */
@Component
class TimezoneCheck implements BeanFactoryPostProcessor {

	@Override
	public void postProcessBeanFactory(ConfigurableListableBeanFactory beanFactory) {
		DayCalendar.configuredZone(beanFactory.getBean(Environment.class));
	}

}
