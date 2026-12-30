package sammich.dashboard;

import org.junit.jupiter.api.Test;
import org.springframework.test.context.TestPropertySource;

import sammich.RestTests;

/** Every request counts as allowed here, so unknown paths of the API reach the dashboard's handler. */
@TestPropertySource(properties = "sammich.dashboard.location=classpath:/example-dashboard/")
class DashboardApiPathTests extends RestTests {

	@Test
	void unknownPathsOfTheApiKeepTheirErrorFormat() {
		assertProblem(get("/api"), 404, "NOT_FOUND");
		assertProblem(get("/api/v1/unknown"), 404, "NOT_FOUND");
		assertProblem(get("/%61pi/v1/unknown"), 404, "NOT_FOUND");
		assertProblem(get("/mcp/unknown"), 404, "NOT_FOUND");
		assertProblem(post("/api/v1/unknown", "{}"), 404, "NOT_FOUND");
		assertProblem(delete("/api/v1/summary/today"), 405, "REQUEST_NOT_SUPPORTED");
	}

	@Test
	void filesCanOnlyBeRead() {
		assertProblem(post("/", "{}"), 405, "REQUEST_NOT_SUPPORTED");
	}

}
