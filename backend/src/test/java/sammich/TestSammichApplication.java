package sammich;

import org.springframework.boot.SpringApplication;

public class TestSammichApplication {

	public static void main(String[] args) {
		SpringApplication.from(SammichApplication::main).with(TestcontainersConfiguration.class).run(args);
	}

}
