package sammich.meal;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class RequestHashTests {

	private static final UUID PRODUCT = UUID.fromString("c0a4d6de-91a7-4f0b-8a44-5a3f6c1b7d20");

	private static final Instant TIME = Instant.parse("2026-12-29T07:15:00Z");

	@Test
	void comparesNumbersByValue() {
		assertThat(hash(product("250", Unit.BASE))).isEqualTo(hash(product("250.0", null)))
			.isEqualTo(hash(product("2.5e2", Unit.BASE)))
			.matches("[0-9a-f]{64}");
		assertThat(hash(estimate("Banana", "0"))).isEqualTo(hash(estimate(" Banana ", "0.00")));
	}

	@Test
	void differsForEveryPartOfTheContent() {
		ItemInput product = product("250", Unit.BASE);
		ItemInput estimate = estimate("Banana", "105");

		assertThat(List.of(hash(product), hash(product("250.001", Unit.BASE)), hash(product("250", Unit.SERVING)),
				hash(new ItemInput(new UUID(0, 1), new BigDecimal("250"), null, null)), hash(estimate),
				hash(estimate("banana", "105")), hash(estimate("Banana", "106")), hash(product, estimate),
				hash(estimate, product), hash(product, product), RequestHash.of(List.of(product), TIME),
				RequestHash.of(List.of(product), TIME.plusNanos(1))))
			.doesNotHaveDuplicates();
	}

	/** Moving a value between two fields must not lead to the same text. */
	@Test
	void differsIfDigitsMoveBetweenFields() {
		assertThat(hash(estimate("Tea", "1", "23", "4", "5"))).isNotEqualTo(hash(estimate("Tea", "12", "3", "4", "5")));
		assertThat(hash(estimate("Tea1", "2", "3", "4", "5"))).isNotEqualTo(hash(estimate("Tea", "12", "3", "4", "5")));
	}

	/**
	 * The descriptions contain exactly what the hashed form has between two estimates, and what
	 * simpler forms with separators, quotes or line breaks would have.
	 */
	@Test
	void descriptionCannotImitateFollowingItems() {
		ItemInput tea = estimate("Tea", "1", "2", "3", "4");
		ItemInput milk = estimate("Milk", "5", "6", "7", "8");
		String expected = hash(tea, milk);

		for (String structure : List.of("1:11:21:31:48:ESTIMATE4:Milk", "3:Tea1:11:21:31:48:ESTIMATE4:Milk",
				"|1|2|3|4|ESTIMATE|Milk", ",1,2,3,4,ESTIMATE,Milk", "\n1\n2\n3\n4\nESTIMATE\nMilk",
				"\",\"kcal\":1,\"protein\":2,\"carbs\":3,\"fat\":4},{\"description\":\"Milk", "1234ESTIMATEMilk")) {
			assertThat(hash(estimate("Tea" + structure, "5", "6", "7", "8"))).isNotEqualTo(expected);
			assertThat(hash(estimate(structure, "5", "6", "7", "8"))).isNotEqualTo(expected);
		}
		// The same characters, divided differently between two descriptions.
		assertThat(hash(estimate("Tea8:ESTIMATE", "1"), estimate("Milk", "1")))
			.isNotEqualTo(hash(estimate("Tea", "1"), estimate("8:ESTIMATEMilk", "1")));
	}

	private static String hash(ItemInput... items) {
		return RequestHash.of(List.of(items), null);
	}

	private static ItemInput product(String amount, Unit unit) {
		return new ItemInput(PRODUCT, new BigDecimal(amount), unit, null);
	}

	private static ItemInput estimate(String description, String kcal) {
		return estimate(description, kcal, "1", "1", "1");
	}

	private static ItemInput estimate(String description, String kcal, String protein, String carbs, String fat) {
		return new ItemInput(null, null, null, new EstimateInput(description, new BigDecimal(kcal),
				new BigDecimal(protein), new BigDecimal(carbs), new BigDecimal(fat)));
	}

}
