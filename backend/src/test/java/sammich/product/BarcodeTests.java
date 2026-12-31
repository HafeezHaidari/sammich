package sammich.product;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;

import static org.assertj.core.api.Assertions.assertThat;

class BarcodeTests {

	@ParameterizedTest
	@CsvSource({ "40000008,40000008", "400000000008,400000000008", "4000000000006,4000000000006",
			"14000000000003,14000000000003", "'4 000000 000006',4000000000006", "' 4-000000-000006 ',4000000000006",
			"0012345678905,0012345678905" })
	void acceptsBarcodes(String text, String expected) {
		assertThat(Barcode.normalize(text)).isEqualTo(expected);
	}

	@ParameterizedTest
	@NullAndEmptySource
	@ValueSource(strings = { " - ", "4000000000007", "40000007", "400000000009", "14000000000004", "4000000000060",
			"400000000000A", "000000", "0000000", "000000000", "0000000000", "00000000000", "000000000000000",
			"\u0664\u0660\u0660\u0660\u0660\u0660\u0660\u0660\u0660\u0660\u0660\u0660\u0666",
			"\uff14000000000006", "4000000000006\n", "4000000000006/..", "4000000000006?x" })
	void rejectsEverythingElse(String text) {
		assertThat(Barcode.normalize(text)).isNull();
	}

	@Test
	void everySingleWrongDigitIsNoticed() {
		String right = "4000000000006";
		for (int i = 0; i < right.length(); i++) {
			for (char digit = '0'; digit <= '9'; digit++) {
				String text = right.substring(0, i) + digit + right.substring(i + 1);
				assertThat(Barcode.normalize(text)).isEqualTo(text.equals(right) ? right : null);
			}
		}
	}

}
