package sammich.product;

import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.function.Function;

import org.hibernate.exception.ConstraintViolationException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionOperations;

import sammich.common.InvalidField;
import sammich.common.NotFoundException;
import sammich.common.Texts;
import sammich.common.ValidationException;

/** All rules for products. Used by REST and the MCP tools. */
@Service
public class ProductService {

	private static final String UNIQUE_INDEX = "product_name_brand_unique";

	private static final int MAX_QUERY_LENGTH = 200;

	private static final int DEFAULT_LIMIT = 5;

	private static final int MAX_LIMIT = 20;

	private final ProductRepository repository;

	private final CandidateQueries candidates;

	private final TransactionOperations transaction;

	private final Clock clock;

	ProductService(ProductRepository repository, CandidateQueries candidates, TransactionOperations transaction,
			Clock clock) {
		this.repository = repository;
		this.candidates = candidates;
		this.transaction = transaction;
		this.clock = clock;
	}

	/** Returns every error of the input. Saving checks again, so calling this first is optional. */
	public List<InvalidField> validate(ProductInput input) {
		return LabelRules.apply(input).errors();
	}

	public SaveResult create(ProductInput input) {
		return save(input, ProductEntity::new);
	}

	/** Replaces all values. Omitted optional values become null. */
	public SaveResult replace(UUID id, ProductInput input) {
		return save(input, (now) -> find(id));
	}

	public Product get(UUID id) {
		return find(id).toProduct();
	}

	/** Returns every error of a search. Searching checks again, so calling this first is optional. */
	public List<InvalidField> validateSearch(String query, Integer limit) {
		List<InvalidField> errors = new ArrayList<>();
		String text = Texts.trim(query);
		if (text != null && (text.isEmpty() || Texts.length(text) > MAX_QUERY_LENGTH)) {
			errors.add(new InvalidField("query", "must have 1 to " + MAX_QUERY_LENGTH + " characters"));
		}
		if (text != null && !Texts.isStorable(text)) {
			errors.add(new InvalidField("query", "contains invalid characters"));
		}
		if (limit != null && (limit < 1 || limit > MAX_LIMIT)) {
			errors.add(new InvalidField("limit", "must be between 1 and " + MAX_LIMIT));
		}
		return errors;
	}

	/**
	 * @param query null returns the most recently logged products
	 * @param limit null for the default
	 */
	public List<Candidate> search(String query, Integer limit) {
		List<InvalidField> errors = validateSearch(query, limit);
		if (!errors.isEmpty()) {
			throw new ValidationException(errors);
		}
		String text = Texts.trim(query);
		int maxResults = (limit != null) ? limit : DEFAULT_LIMIT;
		return (text != null) ? this.candidates.search(text, maxResults)
				: this.candidates.findRecentlyLogged(maxResults);
	}

	/**
	 * The unique index decides about duplicates, because a check before writing would miss a
	 * simultaneous request. The failed transaction is over before the existing product is read.
	 */
	private SaveResult save(ProductInput input, Function<Instant, ProductEntity> target) {
		LabelRules.Result label = LabelRules.apply(input);
		if (!label.errors().isEmpty()) {
			throw new ValidationException(label.errors());
		}
		try {
			Product product = this.transaction.execute((status) -> {
				Instant now = this.clock.instant();
				ProductEntity entity = target.apply(now);
				entity.setValues(label.name(), label.brand(), label.basis(), label.per100(), label.servingSize(), now);
				return this.repository.saveAndFlush(entity).toProduct();
			});
			return new SaveResult.Saved(product, LabelRules.warnings(label.per100()));
		}
		catch (DataIntegrityViolationException ex) {
			if (ex.getCause() instanceof ConstraintViolationException violation
					&& UNIQUE_INDEX.equals(violation.getConstraintName())) {
				return new SaveResult.Duplicate(this.candidates.findByNameAndBrand(label.name(), label.brand()));
			}
			throw ex;
		}
	}

	private ProductEntity find(UUID id) {
		return this.repository.findById(id).orElseThrow(() -> new NotFoundException("Product not found."));
	}

}
