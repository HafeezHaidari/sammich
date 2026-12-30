package sammich.product;

import java.util.List;

/** Outcome of creating or replacing a product. */
public sealed interface SaveResult {

	record Saved(Product product, List<LabelWarning> warnings) implements SaveResult {
	}

	/** Nothing was stored, because the candidates already have this name and brand. */
	record Duplicate(List<Candidate> candidates) implements SaveResult {
	}

}
