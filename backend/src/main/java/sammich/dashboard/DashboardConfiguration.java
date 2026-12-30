package sammich.dashboard;

import java.io.IOException;
import java.util.Map;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnResource;
import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.Ordered;
import org.springframework.web.servlet.handler.SimpleUrlHandlerMapping;

/**
 * Serves the dashboard if its files are there. The image contains them. In a local build they are missing, and then
 * unknown paths get the same errors as below /api/.
 */
@Configuration(proxyBeanMethods = false)
@ConditionalOnWebApplication
@ConditionalOnResource(resources = DashboardConfiguration.LOCATION + "index.html")
class DashboardConfiguration {

	/** Can be set to the folder of a local build, or to that of a test. */
	static final String LOCATION = "${sammich.dashboard.location:classpath:/dashboard/}";

	/** After the controllers and /mcp, before Spring Boot's own handler for static files. */
	@Bean
	SimpleUrlHandlerMapping dashboardMapping(@Value(LOCATION) String location) throws IOException {
		return new SimpleUrlHandlerMapping(Map.of("/**", new DashboardHandler(DashboardFiles.load(location))),
				Ordered.LOWEST_PRECEDENCE - 10);
	}

}
