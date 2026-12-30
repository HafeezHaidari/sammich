package sammich;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.security.autoconfigure.UserDetailsServiceAutoConfiguration;

/** Without the exclusion, Spring Boot would generate a user and write its password to the log. */
@SpringBootApplication(exclude = UserDetailsServiceAutoConfiguration.class)
public class SammichApplication {

	public static void main(String[] args) {
		SpringApplication.run(SammichApplication.class, args);
	}

}
