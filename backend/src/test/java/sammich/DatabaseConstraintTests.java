package sammich;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Stream;

import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.postgresql.util.PSQLException;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.SpringBootTest.WebEnvironment;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.transaction.AfterTransaction;
import org.springframework.transaction.annotation.Transactional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatExceptionOfType;
import static org.junit.jupiter.params.provider.Arguments.arguments;

/**
 * Shows that the database itself enforces the rules. Each test runs in a transaction that is
 * rolled back. A rejected statement aborts that transaction, so it must be the last one.
 */
@Import(TestcontainersConfiguration.class)
@SpringBootTest(webEnvironment = WebEnvironment.NONE)
@Transactional
class DatabaseConstraintTests {

	private static final OffsetDateTime TIME = OffsetDateTime.parse("2026-01-15T12:00:00Z");

	private static final LocalDate DATE = LocalDate.parse("2026-01-15");

	/** Rows that exist before every test, so that other rows can reference them. */
	private static final UUID STORED_TOKEN = UUID.fromString("00000000-0000-0000-0000-000000000001");

	private static final UUID STORED_PRODUCT = UUID.fromString("00000000-0000-0000-0000-000000000002");

	private static final UUID STORED_LOG = UUID.fromString("00000000-0000-0000-0000-000000000003");

	private static final UUID UNKNOWN_ID = UUID.fromString("00000000-0000-0000-0000-000000000099");

	@Autowired
	private JdbcTemplate jdbcTemplate;

	@BeforeEach
	void insertReferencedRows() {
		insert(accessToken().with("id", STORED_TOKEN).with("token_hash", "a".repeat(64)));
		insert(product().with("id", STORED_PRODUCT).with("name", "Stored Product"));
		insert(mealLog().with("id", STORED_LOG));
	}

	@AfterTransaction
	void leavesNoDataBehind() {
		for (String table : List.of("access_token", "product", "meal_log", "meal_entry", "targets")) {
			assertThat(count(table)).as(table).isZero();
		}
	}

	// Accepted rows

	@Test
	void acceptsAccessTokenOfEveryKind() {
		List<String> kinds = List.of("ASSISTANT", "SHORTCUT", "WIDGET", "SESSION");
		for (int i = 0; i < kinds.size(); i++) {
			insert(accessToken().with("kind", kinds.get(i)).with("token_hash", ("0" + i).repeat(32)));
		}

		assertThat(count("access_token")).isEqualTo(1 + kinds.size());
	}

	@Test
	void acceptsProductWithOnlyRequiredValues() {
		insert(product());

		assertThat(count("product")).isEqualTo(2);
	}

	@Test
	void acceptsProductWithAllValuesAtTheirLimits() {
		insert(product().with("name", "n".repeat(200))
			.with("brand", "b".repeat(200))
			.with("basis", "ML")
			.with("kcal", number("0"))
			.with("carbs", number("4"))
			.with("polyols", number("4"))
			.with("fibre", number("0"))
			.with("serving_size", number("0.01")));

		assertThat(count("product")).isEqualTo(2);
	}

	@Test
	void acceptsSameProductNameWithDifferentBrands() {
		insert(product());
		insert(product().with("brand", "Example Dairy"));
		insert(product().with("brand", "Other Dairy"));

		assertThat(count("product")).isEqualTo(4);
	}

	@Test
	void acceptsSeveralMealLogsWithoutIdempotencyKeyOrToken() {
		insert(mealLog());
		insert(mealLog());

		assertThat(count("meal_log")).isEqualTo(3);
	}

	@Test
	void acceptsMealLogWithIdempotencyKeyAndToken() {
		insert(mealLog().with("idempotency_key", "k".repeat(8)).with("access_token_id", STORED_TOKEN));
		insert(mealLog().with("idempotency_key", "k".repeat(100)).with("access_token_id", STORED_TOKEN));

		assertThat(count("meal_log")).isEqualTo(3);
	}

	@Test
	void acceptsEntryWithProduct() {
		insert(productEntry());

		assertThat(count("meal_entry")).isEqualTo(1);
	}

	@Test
	void acceptsEstimate() {
		insert(estimate().with("name", "n".repeat(410)));

		assertThat(count("meal_entry")).isEqualTo(1);
	}

	@ParameterizedTest
	@ValueSource(strings = { "kcal", "protein", "carbs", "fat" })
	void acceptsTargetsWithOnlyOneValue(String column) {
		insert(targets().with(column, number("0.1")));

		assertThat(count("targets")).isEqualTo(1);
	}

	// Rejected rows

	@ParameterizedTest(name = "{0} [{index}]")
	@MethodSource
	void rejectsInvalidValue(String constraint, Row row) {
		assertViolates(constraint, () -> insert(row));
	}

	static Stream<Arguments> rejectsInvalidValue() {
		return Stream.of(
				arguments("access_token_kind_valid", accessToken().with("kind", "ADMIN")),
				arguments("access_token_kind_valid", accessToken().with("kind", "assistant")),
				arguments("access_token_label_length", accessToken().with("label", "")),
				arguments("access_token_label_length", accessToken().with("label", "l".repeat(101))),
				arguments("access_token_label_not_blank", accessToken().with("label", " \t\n")),
				arguments("access_token_token_hash_format", accessToken().with("token_hash", "b".repeat(63))),
				arguments("access_token_token_hash_format", accessToken().with("token_hash", "b".repeat(65))),
				arguments("access_token_token_hash_format", accessToken().with("token_hash", "B".repeat(64))),
				arguments("access_token_token_hash_format", accessToken().with("token_hash", "g".repeat(64))),
				arguments("access_token_token_hash_format", accessToken().with("token_hash", "b".repeat(64) + "\n")),

				arguments("product_name_length", product().with("name", "")),
				arguments("product_name_length", product().with("name", "n".repeat(201))),
				arguments("product_name_not_blank", product().with("name", " \t\n")),
				arguments("product_brand_length", product().with("brand", "b".repeat(201))),
				arguments("product_brand_not_whitespace", product().with("brand", " \t\n")),
				arguments("product_basis_valid", product().with("basis", "KG")),
				arguments("product_basis_valid", product().with("basis", "g")),
				arguments("product_kcal_not_negative", product().with("kcal", number("-0.01"))),
				arguments("product_protein_not_negative", product().with("protein", number("-0.01"))),
				arguments("product_carbs_not_negative", product().with("carbs", number("-0.01"))),
				arguments("product_fat_not_negative", product().with("fat", number("-0.01"))),
				arguments("product_fibre_not_negative", product().with("fibre", number("-0.01"))),
				arguments("product_polyols_not_negative", product().with("polyols", number("-0.01"))),
				arguments("product_polyols_within_carbs",
						product().with("carbs", number("4")).with("polyols", number("4.01"))),
				arguments("product_serving_size_positive", product().with("serving_size", number("0"))),
				arguments("product_serving_size_positive", product().with("serving_size", number("-0.01"))),

				arguments("meal_log_idempotency_key_length", mealLog().with("idempotency_key", "k".repeat(7))),
				arguments("meal_log_idempotency_key_length", mealLog().with("idempotency_key", "k".repeat(101))),
				arguments("meal_log_request_hash_format", mealLog().with("request_hash", "c".repeat(63))),
				arguments("meal_log_request_hash_format", mealLog().with("request_hash", "c".repeat(65))),
				arguments("meal_log_request_hash_format", mealLog().with("request_hash", "C".repeat(64))),
				arguments("meal_log_request_hash_format", mealLog().with("request_hash", "g".repeat(64))),

				arguments("meal_entry_name_length", estimate().with("name", "")),
				arguments("meal_entry_name_length", estimate().with("name", "n".repeat(411))),
				arguments("meal_entry_name_not_blank", estimate().with("name", " \t\n")),
				arguments("meal_entry_basis_valid", productEntry().with("basis", "KG")),
				arguments("meal_entry_amount_positive", productEntry().with("amount", number("0"))),
				arguments("meal_entry_amount_positive", productEntry().with("amount", number("-0.01"))),
				arguments("meal_entry_kcal_per_100_not_negative",
						productEntry().with("kcal_per_100", number("-0.01"))),
				arguments("meal_entry_protein_per_100_not_negative",
						productEntry().with("protein_per_100", number("-0.01"))),
				arguments("meal_entry_carbs_per_100_not_negative",
						productEntry().with("carbs_per_100", number("-0.01"))),
				arguments("meal_entry_fat_per_100_not_negative",
						productEntry().with("fat_per_100", number("-0.01"))),
				arguments("meal_entry_kcal_not_negative", estimate().with("kcal", number("-0.01"))),
				arguments("meal_entry_protein_not_negative", estimate().with("protein", number("-0.01"))),
				arguments("meal_entry_carbs_not_negative", estimate().with("carbs", number("-0.01"))),
				arguments("meal_entry_fat_not_negative", estimate().with("fat", number("-0.01"))),

				arguments("targets_kcal_positive", targets().with("kcal", number("0"))),
				arguments("targets_protein_positive", targets().with("protein", number("0"))),
				arguments("targets_carbs_positive", targets().with("carbs", number("0"))),
				arguments("targets_fat_positive", targets().with("fat", number("-0.1"))));
	}

	/** BigDecimal has no NaN, so the value is written as an SQL literal. */
	@ParameterizedTest(name = "{0}")
	@CsvSource(textBlock = """
			product_kcal_not_negative,               product,    kcal
			product_protein_not_negative,            product,    protein
			product_carbs_not_negative,              product,    carbs
			product_fat_not_negative,                product,    fat
			product_fibre_not_negative,              product,    fibre
			product_polyols_not_negative,            product,    polyols
			product_serving_size_positive,           product,    serving_size
			meal_entry_amount_positive,              meal_entry, amount
			meal_entry_kcal_per_100_not_negative,    meal_entry, kcal_per_100
			meal_entry_protein_per_100_not_negative, meal_entry, protein_per_100
			meal_entry_carbs_per_100_not_negative,   meal_entry, carbs_per_100
			meal_entry_fat_per_100_not_negative,     meal_entry, fat_per_100
			meal_entry_kcal_not_negative,            meal_entry, kcal
			meal_entry_protein_not_negative,         meal_entry, protein
			meal_entry_carbs_not_negative,           meal_entry, carbs
			meal_entry_fat_not_negative,             meal_entry, fat
			targets_kcal_positive,                   targets,    kcal
			targets_protein_positive,                targets,    protein
			targets_carbs_positive,                  targets,    carbs
			targets_fat_positive,                    targets,    fat
			""")
	void rejectsNaN(String constraint, String table, String column) {
		insert(productEntry());
		insert(targets());

		assertViolates(constraint,
				() -> this.jdbcTemplate.update("UPDATE " + table + " SET " + column + " = 'NaN'"));
	}

	@Test
	void rejectsProductNameInDifferentCase() {
		insert(product().with("name", "Käse Natur").with("brand", "Example Dairy"));

		assertViolates("product_name_brand_unique",
				() -> insert(product().with("name", "KÄSE natur").with("brand", "EXAMPLE dairy")));
	}

	@Test
	void rejectsSameProductWithMissingAndEmptyBrand() {
		insert(product().with("brand", null));

		assertViolates("product_name_brand_unique", () -> insert(product().with("brand", "")));
	}

	@Test
	void rejectsReusedIdempotencyKey() {
		insert(mealLog().with("idempotency_key", "example-key"));

		assertViolates("meal_log_idempotency_key_unique",
				() -> insert(mealLog().with("idempotency_key", "example-key")));
	}

	@Test
	void rejectsReusedTokenHash() {
		insert(accessToken());

		assertViolates("access_token_token_hash_unique", () -> insert(accessToken()));
	}

	@ParameterizedTest(name = "{0}")
	@MethodSource
	void rejectsReusedPrimaryKey(String constraint, Row row, Row sameKey) {
		insert(row);

		assertViolates(constraint, () -> insert(sameKey));
	}

	static Stream<Arguments> rejectsReusedPrimaryKey() {
		UUID id = UNKNOWN_ID;
		return Stream.of(
				arguments("access_token_pk", accessToken().with("id", id),
						accessToken().with("id", id).with("token_hash", "d".repeat(64))),
				arguments("product_pk", product().with("id", id), product().with("id", id).with("name", "Other")),
				arguments("meal_log_pk", mealLog().with("id", id), mealLog().with("id", id)),
				arguments("meal_entry_pk", estimate().with("id", id), estimate().with("id", id)),
				arguments("targets_pk", targets(), targets()));
	}

	@ParameterizedTest
	@ValueSource(strings = { "product_id", "basis", "amount", "kcal_per_100", "protein_per_100", "carbs_per_100",
			"fat_per_100" })
	void rejectsMixtureOfProductEntryAndEstimate(String column) {
		Object value = productEntry().values().get(column);

		assertViolates("meal_entry_product_or_estimate", () -> insert(estimate().with(column, value)));
	}

	@ParameterizedTest
	@ValueSource(strings = { "product_id", "basis", "amount", "kcal_per_100", "protein_per_100", "carbs_per_100",
			"fat_per_100" })
	void rejectsIncompleteProductEntry(String column) {
		assertViolates("meal_entry_product_or_estimate", () -> insert(productEntry().with(column, null)));
	}

	@Test
	void rejectsProductEntryWithoutSnapshot() {
		assertViolates("meal_entry_product_or_estimate",
				() -> insert(productEntry().with("kcal_per_100", null)
					.with("protein_per_100", null)
					.with("carbs_per_100", null)
					.with("fat_per_100", null)));
	}

	@Test
	void rejectsProductEntryMarkedAsEstimate() {
		assertViolates("meal_entry_product_or_estimate", () -> insert(productEntry().with("estimated", true)));
	}

	@Test
	void rejectsEstimateNotMarkedAsEstimate() {
		assertViolates("meal_entry_product_or_estimate", () -> insert(estimate().with("estimated", false)));
	}

	// Foreign keys

	@Test
	void rejectsMealLogWithUnknownToken() {
		assertViolates("meal_log_access_token_fk", () -> insert(mealLog().with("access_token_id", UNKNOWN_ID)));
	}

	@Test
	void rejectsEntryWithUnknownMealLog() {
		assertViolates("meal_entry_meal_log_fk", () -> insert(estimate().with("meal_log_id", UNKNOWN_ID)));
	}

	@Test
	void rejectsEntryWithUnknownProduct() {
		assertViolates("meal_entry_product_fk", () -> insert(productEntry().with("product_id", UNKNOWN_ID)));
	}

	@Test
	void rejectsDeletingUsedProduct() {
		insert(productEntry());

		assertViolates("meal_entry_product_fk", () -> delete("product", STORED_PRODUCT));
	}

	@Test
	void rejectsDeletingMealLogWithEntries() {
		insert(estimate());

		assertViolates("meal_entry_meal_log_fk", () -> delete("meal_log", STORED_LOG));
	}

	@Test
	void rejectsDeletingUsedToken() {
		insert(mealLog().with("access_token_id", STORED_TOKEN));

		assertViolates("meal_log_access_token_fk", () -> delete("access_token", STORED_TOKEN));
	}

	@Test
	void deletingEntryKeepsMealLog() {
		Row entry = productEntry();
		insert(entry);

		delete("meal_entry", (UUID) entry.values().get("id"));

		assertThat(count("meal_entry")).isZero();
		assertThat(count("meal_log")).isEqualTo(1);
	}

	// Search

	@Test
	void findsMisspelledNameThroughTrigramIndex() {
		insert(product().with("name", "Skyr Natur"));
		insert(product().with("name", "Tomato Soup"));

		assertFoundThroughIndex("lower(name || ' ' || coalesce(brand, '')) % lower('Skir Natur')", "Skyr Natur");
	}

	/** The brand lowers the plain similarity, so this uses word similarity. The same index serves both. */
	@Test
	void findsMisspelledNameOfBrandedProductThroughTrigramIndex() {
		insert(product().with("name", "Skyr Natur").with("brand", "Example Dairy"));
		insert(product().with("name", "Tomato Soup").with("brand", "Example Kitchen"));

		assertFoundThroughIndex("lower('Skyr Natr') <% lower(name || ' ' || coalesce(brand, ''))", "Skyr Natur");
	}

	private void assertFoundThroughIndex(String condition, String expectedName) {
		String search = "SELECT name FROM product WHERE " + condition;
		// The planner prefers a sequential scan on tiny tables. This shows that the index fits the query.
		this.jdbcTemplate.execute("SET LOCAL enable_seqscan = off");

		assertThat(this.jdbcTemplate.queryForList(search, String.class)).containsExactly(expectedName);
		assertThat(String.join("\n", this.jdbcTemplate.queryForList("EXPLAIN " + search, String.class)))
			.contains("product_search_idx");
	}

	// Valid rows. All values are invented.

	private static Row accessToken() {
		return new Row("access_token", Map.of()).with("id", UUID.randomUUID())
			.with("kind", "WIDGET")
			.with("label", "Example label")
			.with("token_hash", "b".repeat(64))
			.with("created_at", TIME);
	}

	private static Row product() {
		return new Row("product", Map.of()).with("id", UUID.randomUUID())
			.with("name", "Example Product")
			.with("basis", "G")
			.with("kcal", number("63"))
			.with("protein", number("11"))
			.with("carbs", number("4"))
			.with("fat", number("0.2"))
			.with("created_at", TIME)
			.with("updated_at", TIME);
	}

	private static Row mealLog() {
		return new Row("meal_log", Map.of()).with("id", UUID.randomUUID())
			.with("request_hash", "c".repeat(64))
			.with("created_at", TIME);
	}

	private static Row estimate() {
		return new Row("meal_entry", Map.of()).with("id", UUID.randomUUID())
			.with("meal_log_id", STORED_LOG)
			.with("name", "Example Estimate")
			.with("estimated", true)
			.with("kcal", number("157.5"))
			.with("protein", number("27.5"))
			.with("carbs", number("10"))
			.with("fat", number("0.5"))
			.with("eaten_at", TIME)
			.with("local_date", DATE)
			.with("created_at", TIME)
			.with("updated_at", TIME);
	}

	private static Row productEntry() {
		return estimate().with("name", "Stored Product")
			.with("estimated", false)
			.with("product_id", STORED_PRODUCT)
			.with("basis", "G")
			.with("amount", number("250"))
			.with("kcal_per_100", number("63"))
			.with("protein_per_100", number("11"))
			.with("carbs_per_100", number("4"))
			.with("fat_per_100", number("0.2"));
	}

	private static Row targets() {
		return new Row("targets", Map.of()).with("effective_from", DATE);
	}

	private static BigDecimal number(String value) {
		return new BigDecimal(value);
	}

	private void insert(Row row) {
		String columns = String.join(", ", row.values().keySet());
		String placeholders = String.join(", ", Collections.nCopies(row.values().size(), "?"));
		this.jdbcTemplate.update("INSERT INTO " + row.table() + " (" + columns + ") VALUES (" + placeholders + ")",
				row.values().values().toArray());
	}

	private void delete(String table, UUID id) {
		assertThat(this.jdbcTemplate.update("DELETE FROM " + table + " WHERE id = ?", id)).isEqualTo(1);
	}

	private int count(String table) {
		return this.jdbcTemplate.queryForObject("SELECT count(*) FROM " + table, Integer.class);
	}

	private static void assertViolates(String constraint, ThrowingCallable statement) {
		assertThatExceptionOfType(DataIntegrityViolationException.class).isThrownBy(statement)
			.havingRootCause()
			.isInstanceOfSatisfying(PSQLException.class, (exception) -> assertThat(
					exception.getServerErrorMessage().getConstraint())
				.isEqualTo(constraint));
	}

	/** A table row. {@link #with} returns a copy with one value changed. */
	private record Row(String table, Map<String, Object> values) {

		Row with(String column, Object value) {
			Map<String, Object> changed = new LinkedHashMap<>(this.values);
			changed.put(column, value);
			return new Row(this.table, changed);
		}

	}

}
