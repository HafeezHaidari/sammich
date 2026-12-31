package sammich.product;

import java.util.ArrayList;
import java.util.List;

import org.springframework.stereotype.Service;

import sammich.common.InvalidField;
import sammich.common.ValidationException;

/**
 * Suggests the values of a product from Open Food Facts and stores nothing, see "Barcode lookup" in
 * docs/ARCHITECTURE.md. It does not use the database, so a slow answer blocks no connection.
 */
@Service
class BarcodeLookup {

	private static final String SOURCE_NAME = "Open Food Facts";

	private static final String SOURCE_URL = "https://world.openfoodfacts.org/product/";

	private final OpenFoodFactsClient client;

	BarcodeLookup(OpenFoodFactsClient client) {
		this.client = client;
	}

	enum Status {

		FOUND, INCOMPLETE, NOT_FOUND, UNAVAILABLE

	}

	record Source(String name, String url) {
	}

	/**
	 * @param product null if there is none
	 * @param problems why the product cannot be saved as it is
	 * @param source null if there is no product
	 */
	record Result(Status status, ProductInput product, List<InvalidField> problems, List<LabelWarning> warnings,
			Source source) {
	}

	List<InvalidField> validate(String barcode) {
		if (barcode == null) {
			return List.of(new InvalidField("barcode", "is required"));
		}
		return (Barcode.normalize(barcode) != null) ? List.of() : List.of(new InvalidField("barcode",
				"must have 8, 12, 13 or 14 digits, and the last one must be the right check digit"));
	}

	Result find(String text) {
		List<InvalidField> errors = validate(text);
		if (!errors.isEmpty()) {
			throw new ValidationException(errors);
		}
		String barcode = Barcode.normalize(text);
		return switch (this.client.find(barcode)) {
			case OpenFoodFactsClient.Answer.Found found -> suggest(barcode, OpenFoodFactsProduct.read(found.product()));
			case OpenFoodFactsClient.Answer.NotFound _ -> withoutProduct(Status.NOT_FOUND);
			case OpenFoodFactsClient.Answer.Unavailable _ -> withoutProduct(Status.UNAVAILABLE);
		};
	}

	private static Result suggest(String barcode, OpenFoodFactsProduct product) {
		LabelRules.Result checked = LabelRules.apply(product.input());
		boolean complete = checked.errors().isEmpty();
		List<LabelWarning> warnings = new ArrayList<>();
		if (product.unitUnclear()) {
			warnings.add(new LabelWarning(LabelWarning.Code.UNIT_UNCLEAR,
					"The source has the values for grams, but the size of the package or serving in millilitres. "
							+ "Check on the package which unit the values are for."));
		}
		if (complete) {
			warnings.addAll(LabelRules.warnings(checked.per100()));
		}
		return new Result(complete ? Status.FOUND : Status.INCOMPLETE, product.input(), checked.errors(),
				List.copyOf(warnings), new Source(SOURCE_NAME, SOURCE_URL + barcode));
	}

	private static Result withoutProduct(Status status) {
		return new Result(status, null, List.of(), List.of(), null);
	}

}
