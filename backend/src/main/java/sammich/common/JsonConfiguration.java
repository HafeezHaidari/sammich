package sammich.common;

import java.math.BigDecimal;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import tools.jackson.core.JsonGenerator;
import tools.jackson.databind.JacksonModule;
import tools.jackson.databind.SerializationContext;
import tools.jackson.databind.ValueSerializer;
import tools.jackson.databind.module.SimpleModule;

@Configuration(proxyBeanMethods = false)
class JsonConfiguration {

	/** Writes 63.00 as 63 and 100.00 as 100, never as 1E+2. */
	@Bean
	JacksonModule plainNumbers() {
		return new SimpleModule("plain-numbers").addSerializer(BigDecimal.class, new ValueSerializer<BigDecimal>() {
			@Override
			public void serialize(BigDecimal value, JsonGenerator generator, SerializationContext context) {
				generator.writeNumber(value.stripTrailingZeros().toPlainString());
			}
		});
	}

}
