package sammich.meal;

import java.net.http.HttpResponse;
import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Import;
import tools.jackson.databind.JsonNode;

import sammich.RestTests;
import sammich.TestClock;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;

@Import(TestClock.Configuration.class)
class DayRestTests extends RestTests {

	private static final String TODAY = "/api/v1/summary/today";

	private static final String DAYS = "/api/v1/days";

	/** Everything after the date and time of a day without entries and targets. */
	private static final String EMPTY = """
			"kcal":{"consumed":0,"target":null,"remaining":null,"percent":null},\
			"protein":{"consumed":0,"target":null,"remaining":null,"percent":null},\
			"carbs":{"consumed":0,"target":null,"remaining":null,"percent":null},\
			"fat":{"consumed":0,"target":null,"remaining":null,"percent":null},\
			"targetsSet":false,"entryCount":0,"estimatedCount":0""";

	@Autowired
	private TestClock clock;

	@BeforeEach
	void setClock() {
		this.clock.set("2026-12-29T18:42:00.987654Z");
	}

	// Documented JSON

	/** The example from the architecture document. */
	@Test
	void returnsDocumentedSummary() {
		insertTargets("2026-12-01", "2200", "150", null, "70");
		UUID skyr = insertProduct();
		insertProductEntry(skyr, "2026-12-29T07:15:00Z", "157.50", "27.50", "10.00", "0.50");
		insertProductEntry(skyr, "2026-12-29T09:00:00Z", "300.25", "20.20", "40.40", "12.10");
		insertProductEntry(skyr, "2026-12-29T12:00:00Z", "500.00", "30.30", "60.10", "20.20");
		insertProductEntry(skyr, "2026-12-29T16:00:00Z", "387.25", "19.20", "22.50", "15.00");
		insertEstimate("2026-12-29", "2026-12-29T17:00:00Z", "105", "1.3", "27", "0.4");

		HttpResponse<String> response = get(TODAY);

		assertThat(response.statusCode()).isEqualTo(200);
		assertThat(response.headers().firstValue("Content-Type")).hasValue("application/json");
		assertThat(response.body()).isEqualTo("""
				{"date":"2026-12-29","timezone":"Europe/Berlin","updatedAt":"2026-12-29T18:42:00Z",\
				"kcal":{"consumed":1450,"target":2200,"remaining":750,"percent":66},\
				"protein":{"consumed":98.5,"target":150,"remaining":51.5,"percent":66},\
				"carbs":{"consumed":160,"target":null,"remaining":null,"percent":null},\
				"fat":{"consumed":48.2,"target":70,"remaining":21.8,"percent":69},\
				"targetsSet":true,"entryCount":5,"estimatedCount":1}""");
	}

	@Test
	void returnsDocumentedDayWithEntries() {
		insertTargets("2026-12-01", "200", null, null, null);
		UUID skyr = insertProduct();
		UUID estimate = insertEstimate("2026-12-29", "2026-12-29T08:00:00Z", "105.00", "1.30", "27.00", "0.45");
		UUID entry = insertProductEntry(skyr, "2026-12-29T07:15:00Z", "157.50", "27.50", "10.00", "0.50");

		HttpResponse<String> response = get(DAYS + "/2026-12-29");

		assertThat(response.statusCode()).isEqualTo(200);
		assertThat(response.headers().firstValue("Content-Type")).hasValue("application/json");
		assertThat(response.body()).isEqualTo("""
				{"date":"2026-12-29","timezone":"Europe/Berlin","updatedAt":"2026-12-29T18:42:00Z",\
				"kcal":{"consumed":263,"target":200,"remaining":-63,"percent":132},\
				"protein":{"consumed":28.8,"target":null,"remaining":null,"percent":null},\
				"carbs":{"consumed":37,"target":null,"remaining":null,"percent":null},\
				"fat":{"consumed":1,"target":null,"remaining":null,"percent":null},\
				"targetsSet":true,"entryCount":2,"estimatedCount":1,"entries":[\
				{"id":"%s","productId":"%s","name":"Skyr Natur (Example Dairy)","estimated":false,"amount":250,\
				"basis":"G","kcal":158,"protein":27.5,"carbs":10,"fat":0.5,"eatenAt":"2026-12-29T07:15:00Z"},\
				{"id":"%s","productId":null,"name":"Example Estimate","estimated":true,"amount":null,\
				"basis":null,"kcal":105,"protein":1.3,"carbs":27,"fat":0.5,"eatenAt":"2026-12-29T08:00:00Z"}]}"""
			.formatted(entry, skyr, estimate));
	}

	@Test
	void returnsDocumentedRange() {
		insertTargets("2026-12-28", "2000", null, null, null);
		insertEstimate("2026-12-29", "2026-12-29T08:00:00Z", "500", "0", "0", "0");
		String empty = "\"timezone\":\"Europe/Berlin\",\"updatedAt\":\"2026-12-29T18:42:00Z\"," + EMPTY + "}";
		String withTarget = empty.replace("\"targetsSet\":false", "\"targetsSet\":true").replaceFirst("\"target\":null,\"remaining\":null,\"percent\":null",
				"\"target\":2000,\"remaining\":2000,\"percent\":0");
		String withEntry = empty
			.replaceFirst("\"consumed\":0,\"target\":null,\"remaining\":null,\"percent\":null",
					"\"consumed\":500,\"target\":2000,\"remaining\":1500,\"percent\":25")
			.replace("\"targetsSet\":false", "\"targetsSet\":true")
			.replace("\"entryCount\":0,\"estimatedCount\":0", "\"entryCount\":1,\"estimatedCount\":1");

		HttpResponse<String> response = get(DAYS + "?from=2026-12-27&to=2026-12-30");

		assertThat(response.statusCode()).isEqualTo(200);
		assertThat(response.headers().firstValue("Content-Type")).hasValue("application/json");
		assertThat(response.body()).isEqualTo("{\"days\":[{\"date\":\"2026-12-27\"," + empty
				+ ",{\"date\":\"2026-12-28\"," + withTarget + ",{\"date\":\"2026-12-29\"," + withEntry
				+ ",{\"date\":\"2026-12-30\"," + withTarget + "]}");
	}

	@Test
	void returnsDayWithoutEntries() {
		String summary = "{\"date\":\"2026-12-29\",\"timezone\":\"Europe/Berlin\",\"updatedAt\":\"2026-12-29T18:42:00Z\","
				+ EMPTY;

		assertThat(get(TODAY).body()).isEqualTo(summary + "}");
		assertThat(get(DAYS + "/2026-12-29").body()).isEqualTo(summary + ",\"entries\":[]}");
	}

	// Calculation and order

	@Test
	void roundsAfterAdding() {
		for (int i = 0; i < 3; i++) {
			insertEstimate("2026-12-29", "2026-12-29T08:00:00Z", "0.4", "0.33", "0", "0");
		}

		JsonNode day = json(get(DAYS + "/2026-12-29"));

		assertThat(day.path("protein").path("consumed").toString()).isEqualTo("1");
		assertThat(day.path("kcal").path("consumed").toString()).isEqualTo("1");
		assertThat(day.path("entries").values()).extracting((entry) -> entry.path("protein").toString())
			.containsExactly("0.3", "0.3", "0.3");
	}

	@Test
	void ordersEntriesByTimeEatenThenLogged() {
		UUID late = insertEstimate("2026-12-29", "2026-12-29T18:00:00Z", "1", "1", "1", "1");
		UUID second = insertEstimate("2026-12-29", "2026-12-29T08:00:00Z", "1", "1", "1", "1");
		UUID first = insertEstimate("2026-12-29", "2026-12-29T08:00:00Z", "1", "1", "1", "1");
		this.jdbcTemplate.update("UPDATE meal_entry SET created_at = created_at - interval '1 hour' WHERE id = ?",
				first);

		assertThat(json(get(DAYS + "/2026-12-29")).path("entries").values())
			.extracting((entry) -> entry.path("id").asString())
			.containsExactly(first.toString(), second.toString(), late.toString());
	}

	/** The stored day counts, not the time, because the timezone may have changed since. */
	@Test
	void usesStoredDayOfEntries() {
		insertEstimate("2026-12-28", "2026-12-29T08:00:00Z", "100", "0", "0", "0");

		assertThat(entryCount(DAYS + "/2026-12-28")).isEqualTo(1);
		assertThat(entryCount(DAYS + "/2026-12-29")).isZero();
	}

	// Change of day

	@ParameterizedTest
	@CsvSource({ "2026-01-15T22:59:59Z, 2026-01-15", "2026-01-15T23:00:00Z, 2026-01-16",
			"2026-07-15T21:59:59Z, 2026-07-15", "2026-07-15T22:00:00Z, 2026-07-16",
			"2026-03-28T23:00:00Z, 2026-03-29", "2026-03-29T21:59:59Z, 2026-03-29",
			"2026-03-29T22:00:00Z, 2026-03-30", "2026-10-24T22:00:00Z, 2026-10-25",
			"2026-10-25T22:59:59Z, 2026-10-25", "2026-10-25T23:00:00Z, 2026-10-26" })
	void startsNewDayAtMidnightInBerlin(String now, String expected) {
		this.clock.set(now);
		insertEstimate(expected, now, "100", "0", "0", "0");

		JsonNode summary = json(get(TODAY));

		assertThat(summary.path("date").asString()).isEqualTo(expected);
		assertThat(summary.path("updatedAt").asString()).isEqualTo(now);
		assertThat(summary.path("entryCount").intValue()).isEqualTo(1);
	}

	/** Same instant as in {@link OtherTimezoneTests}. */
	@Test
	void usesBerlinByDefault() {
		assertThat(json(get(TODAY)).path("date").asString()).isEqualTo("2026-12-29");
	}

	// Dates and ranges

	@ParameterizedTest
	@ValueSource(strings = { "2000-01-01", "2099-12-31", "2028-02-29", "2027-06-01" })
	void acceptsDate(String date) {
		assertThat(json(get(DAYS + "/" + date)).path("date").asString()).isEqualTo(date);
		assertThat(dates(date, date)).containsExactly(date);
	}

	@ParameterizedTest
	@ValueSource(strings = { "2026-02-29", "2026-13-01", "2026-04-31", "2026-1-5", "29.12.2026", "20261229", "today",
			"2026-12-29T00:00:00Z", "+2026-12-29", "%20", "1999-12-31", "2100-01-01", "+12026-01-01", "-2026-01-01" })
	void rejectsDate(String date) {
		String encoded = date.replace("+", "%2B");

		assertThat(errors(DAYS + "/" + encoded)).extracting(InvalidFieldText::field).containsExactly("date");
		assertThat(errors(DAYS + "?from=" + encoded + "&to=" + encoded)).extracting(InvalidFieldText::field)
			.containsExactly("from", "to");
	}

	@Test
	void requiresBothDatesOfRange() {
		assertThat(errors(DAYS)).extracting(InvalidFieldText::field, InvalidFieldText::message)
			.containsExactly(tuple("from", "is required"), tuple("to", "is required"));
		assertThat(errors(DAYS + "?from=2026-12-29")).extracting(InvalidFieldText::field).containsExactly("to");
		assertThat(errors(DAYS + "?to=2026-12-29")).extracting(InvalidFieldText::field).containsExactly("from");
		assertThat(errors(DAYS + "?from=&to=2026-12-29")).extracting(InvalidFieldText::field).containsExactly("from");
	}

	@Test
	void limitsRangeTo92Days() {
		List<String> dates = dates("2026-01-01", "2026-04-02");

		assertThat(dates).hasSize(92).doesNotHaveDuplicates().isSorted();
		assertThat(dates.getFirst()).isEqualTo("2026-01-01");
		assertThat(dates.getLast()).isEqualTo("2026-04-02");
		assertThat(errors(DAYS + "?from=2026-01-01&to=2026-04-03")).extracting(InvalidFieldText::field)
			.containsExactly((String) null);
	}

	@Test
	void rejectsRangeThatEndsBeforeItStarts() {
		assertThat(dates("2026-12-28", "2026-12-29")).containsExactly("2026-12-28", "2026-12-29");
		assertThat(errors(DAYS + "?from=2026-12-29&to=2026-12-28"))
			.containsExactly(new InvalidFieldText(null, "from must not be after to"));
	}

	@Test
	void rejectsUnsupportedMethodAndMediaType() {
		assertProblem(send(request(TODAY).DELETE()), 405, "REQUEST_NOT_SUPPORTED");
		assertProblem(send(request(DAYS + "/2026-12-29").header("Accept", "text/html").GET()), 406,
				"REQUEST_NOT_SUPPORTED");
	}

	private record InvalidFieldText(String field, String message) {
	}

	private List<InvalidFieldText> errors(String path) {
		return assertProblem(get(path), 400, "VALIDATION_FAILED").path("errors")
			.values()
			.stream()
			.map((error) -> new InvalidFieldText(error.path("field").isNull() ? null : error.path("field").asString(),
					error.path("message").asString()))
			.toList();
	}

	private List<String> dates(String from, String to) {
		HttpResponse<String> response = get(DAYS + "?from=" + from + "&to=" + to);
		assertThat(response.statusCode()).as(response.body()).isEqualTo(200);
		return json(response).path("days").values().stream().map((day) -> day.path("date").asString()).toList();
	}

	private int entryCount(String path) {
		return json(get(path)).path("entryCount").intValue();
	}

	private UUID insertProduct() {
		UUID id = UUID.randomUUID();
		this.jdbcTemplate.update("""
				INSERT INTO product (id, name, brand, basis, kcal, protein, carbs, fat, created_at, updated_at)
				VALUES (?, 'Skyr Natur', 'Example Dairy', 'G', 63, 11, 4, 0.2, now(), now())""", id);
		return id;
	}

	private UUID insertProductEntry(UUID productId, String eatenAt, String kcal, String protein, String carbs,
			String fat) {
		UUID id = UUID.randomUUID();
		this.jdbcTemplate.update("""
				INSERT INTO meal_entry (id, meal_log_id, product_id, name, estimated, basis, amount, kcal_per_100,
				    protein_per_100, carbs_per_100, fat_per_100, kcal, protein, carbs, fat, eaten_at, local_date,
				    created_at, updated_at)
				VALUES (?, ?, ?, 'Skyr Natur (Example Dairy)', false, 'G', 250, 63, 11, 4, 0.2, ?::numeric,
				    ?::numeric, ?::numeric, ?::numeric, ?::timestamptz, '2026-12-29', now(), now())""", id,
				insertMealLog(), productId, kcal, protein, carbs, fat, eatenAt);
		return id;
	}

}
