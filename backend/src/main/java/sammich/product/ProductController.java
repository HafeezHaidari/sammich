package sammich.product;

import java.io.InputStream;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import tools.jackson.databind.json.JsonMapper;

import sammich.common.ApiException;
import sammich.common.ErrorCode;
import sammich.common.JsonFields;

/** Declares the media types, so that an unsupported one is rejected before anything is stored. */
@RestController
@RequestMapping(path = "/api/v1/products", produces = MediaType.APPLICATION_JSON_VALUE)
class ProductController {

	private final ProductService products;

	private final JsonMapper jsonMapper;

	ProductController(ProductService products, JsonMapper jsonMapper) {
		this.products = products;
		this.jsonMapper = jsonMapper;
	}

	record SearchResponse(List<Candidate> candidates) {
	}

	@PostMapping(consumes = MediaType.APPLICATION_JSON_VALUE)
	@ResponseStatus(HttpStatus.CREATED)
	SaveResult.Saved create(InputStream body) {
		return savedOrThrow(this.products.create(readInput(body)));
	}

	@PutMapping(path = "/{id}", consumes = MediaType.APPLICATION_JSON_VALUE)
	SaveResult.Saved replace(@PathVariable UUID id, InputStream body) {
		return savedOrThrow(this.products.replace(id, readInput(body)));
	}

	@GetMapping("/{id}")
	Product get(@PathVariable UUID id) {
		return this.products.get(id);
	}

	@GetMapping
	SearchResponse search(@RequestParam(required = false) String query,
			@RequestParam(required = false) Integer limit) {
		return new SearchResponse(this.products.search(query, limit));
	}

	private ProductInput readInput(InputStream body) {
		JsonFields fields = JsonFields.read(this.jsonMapper, body);
		ProductInput input = readFields(fields);
		fields.throwIfInvalid(this.products.validate(input));
		return input;
	}

	static ProductInput readFields(JsonFields fields) {
		return new ProductInput(fields.text("name"), fields.text("brand"),
				fields.constant("basis", Basis.class), fields.number("kcal"), fields.number("protein"),
				fields.number("carbs"), fields.number("fat"), fields.number("fibre"), fields.number("polyols"),
				fields.number("valuesPer"), fields.number("servingSize"));
	}

	private static SaveResult.Saved savedOrThrow(SaveResult result) {
		return switch (result) {
			case SaveResult.Saved saved -> saved;
			case SaveResult.Duplicate duplicate -> throw new ApiException(ErrorCode.DUPLICATE_PRODUCT,
					"A product with this name and brand already exists.",
					Map.of("candidates", duplicate.candidates()));
		};
	}

}
