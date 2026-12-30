package sammich.meal;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Instant;
import java.util.HexFormat;
import java.util.List;

import sammich.common.Texts;

/** Identifies the content of a log request, see "Log response" in docs/ARCHITECTURE.md. */
final class RequestHash {

	private RequestHash() {
	}

	/**
	 * @param items already checked. A text that cannot be stored could not be told apart here.
	 * @param eatenAt null if the request has none
	 */
	static String of(List<ItemInput> items, Instant eatenAt) {
		try {
			byte[] content = content(items, eatenAt).getBytes(StandardCharsets.UTF_8);
			return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(content));
		}
		catch (NoSuchAlgorithmException ex) {
			throw new IllegalStateException(ex);
		}
	}

	/**
	 * Every value starts with its length, and the first value of an item decides how many follow. So
	 * no text can look like the end of a value or the start of another item.
	 */
	private static String content(List<ItemInput> items, Instant eatenAt) {
		StringBuilder content = new StringBuilder();
		append(content, (eatenAt != null) ? eatenAt.toString() : "");
		for (ItemInput item : items) {
			EstimateInput estimate = item.estimate();
			if (estimate != null) {
				append(content, "ESTIMATE");
				append(content, Texts.trim(estimate.description()));
				append(content, estimate.kcal());
				append(content, estimate.protein());
				append(content, estimate.carbs());
				append(content, estimate.fat());
			}
			else {
				append(content, ((item.unit() != null) ? item.unit() : Unit.BASE).name());
				append(content, item.productId().toString());
				append(content, item.amount());
			}
		}
		return content.toString();
	}

	/** Compares by value: 250 and 250.0 are the same, 250 and 250.001 are not. */
	private static void append(StringBuilder content, BigDecimal value) {
		append(content, value.stripTrailingZeros().toPlainString());
	}

	private static void append(StringBuilder content, String value) {
		content.append(value.length()).append(':').append(value);
	}

}
