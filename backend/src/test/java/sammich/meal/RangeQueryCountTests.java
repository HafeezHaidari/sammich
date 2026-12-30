package sammich.meal;

import java.lang.reflect.InvocationHandler;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.sql.Connection;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.concurrent.atomic.AtomicInteger;

import javax.sql.DataSource;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.config.BeanPostProcessor;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.datasource.DelegatingDataSource;

import sammich.RestTests;

import static org.assertj.core.api.Assertions.assertThat;

/** Counts every statement the application sends through its data source. */
@Import(RangeQueryCountTests.CountingConfiguration.class)
class RangeQueryCountTests extends RestTests {

	private static final AtomicInteger executions = new AtomicInteger();

	@Test
	void rangeNeedsSameNumberOfQueriesForOneDayAndFor92Days() {
		insertTargets("2026-01-01", "2200", null, null, null);
		insertTargets("2026-02-01", "2000", null, null, null);
		for (int day = 1; day <= 28; day++) {
			String date = "2026-02-%02d".formatted(day);
			insertEstimate(date, date + "T12:00:00Z", "100", "1", "1", "1");
		}

		int forOneDay = countQueries("2026-02-01", "2026-02-01", 1);
		int for92Days = countQueries("2026-01-01", "2026-04-02", 92);

		assertThat(forOneDay).isEqualTo(1);
		assertThat(for92Days).isEqualTo(forOneDay);
	}

	/** Shows that the counter works for more than one query. */
	@Test
	void countsBothQueriesOfDay() {
		executions.set(0);
		assertThat(get("/api/v1/days/2026-02-01").statusCode()).isEqualTo(200);

		assertThat(executions).hasValue(2);
	}

	private int countQueries(String from, String to, int expectedDays) {
		executions.set(0);
		int days = json(get("/api/v1/days?from=" + from + "&to=" + to)).path("days").size();
		int count = executions.get();
		assertThat(days).isEqualTo(expectedDays);
		return count;
	}

	@TestConfiguration(proxyBeanMethods = false)
	static class CountingConfiguration {

		@Bean
		static BeanPostProcessor countingDataSource() {
			return new BeanPostProcessor() {
				@Override
				public Object postProcessAfterInitialization(Object bean, String beanName) {
					return (bean instanceof DataSource dataSource) ? new CountingDataSource(dataSource) : bean;
				}
			};
		}

	}

	private static class CountingDataSource extends DelegatingDataSource {

		CountingDataSource(DataSource target) {
			super(target);
		}

		@Override
		public Connection getConnection() throws SQLException {
			Connection connection = super.getConnection();
			return proxy(Connection.class, (proxy, method, args) -> {
				Object result = invoke(connection, method, args);
				return (result instanceof Statement statement) ? count(statement, method.getReturnType()) : result;
			});
		}

		private static Object count(Statement statement, Class<?> type) {
			return proxy(type, (proxy, method, args) -> {
				if (method.getName().startsWith("execute")) {
					executions.incrementAndGet();
				}
				return invoke(statement, method, args);
			});
		}

		private static Object invoke(Object target, Method method, Object[] args) throws Throwable {
			try {
				return method.invoke(target, args);
			}
			catch (InvocationTargetException ex) {
				throw ex.getCause();
			}
		}

		private static <T> T proxy(Class<T> type, InvocationHandler handler) {
			return type.cast(Proxy.newProxyInstance(RangeQueryCountTests.class.getClassLoader(), new Class<?>[] { type }, handler));
		}

	}

}
