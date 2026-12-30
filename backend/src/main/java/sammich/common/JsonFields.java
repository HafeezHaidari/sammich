package sammich.common;

import java.io.InputStream;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

import tools.jackson.core.exc.JacksonIOException;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.DeserializationFeature;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * Reads the fields of a JSON request body and collects every error. Binding the body directly to
 * a class would stop at the first one. Read all fields, then call {@link #throwIfInvalid}.
 */
public final class JsonFields {

	private final JsonNode body;

	private final Set<String> knownFields = new HashSet<>();

	private final List<InvalidField> errors = new ArrayList<>();

	private JsonFields(JsonNode body) {
		this.body = body;
	}

	public static JsonFields read(JsonMapper mapper, InputStream body) {
		JsonNode node;
		try {
			node = mapper.readerFor(JsonNode.class)
				.with(DeserializationFeature.USE_BIG_DECIMAL_FOR_FLOATS, DeserializationFeature.FAIL_ON_TRAILING_TOKENS,
						DeserializationFeature.FAIL_ON_READING_DUP_TREE_KEY)
				.readValue(body);
		}
		catch (JacksonIOException ex) {
			throw ex;
		}
		catch (JacksonException ex) {
			// The cause is dropped on purpose, because its message quotes the body.
			throw new ValidationException(List.of(new InvalidField(null, "The request body is not valid JSON.")));
		}
		if (node == null || !node.isObject()) {
			throw new ValidationException(List.of(new InvalidField(null, "The request body must be a JSON object.")));
		}
		return new JsonFields(node);
	}

	/** Returns null if the field is missing, null or not a text. */
	public String text(String field) {
		JsonNode value = value(field);
		if (value == null) {
			return null;
		}
		if (!value.isString()) {
			this.errors.add(new InvalidField(field, "must be a text"));
			return null;
		}
		return value.stringValue();
	}

	/** Returns null if the field is missing, null or not a number. */
	public BigDecimal number(String field) {
		JsonNode value = value(field);
		if (value == null) {
			return null;
		}
		if (!value.isNumber()) {
			this.errors.add(new InvalidField(field, "must be a number"));
			return null;
		}
		return value.decimalValue();
	}

	/** Returns null if the field is missing, null or not the exact name of a constant. */
	public <E extends Enum<E>> E constant(String field, Class<E> type) {
		JsonNode value = value(field);
		if (value == null) {
			return null;
		}
		for (E constant : type.getEnumConstants()) {
			if (value.isString() && constant.name().equals(value.stringValue())) {
				return constant;
			}
		}
		this.errors.add(new InvalidField(field, "must be " + Arrays.stream(type.getEnumConstants())
			.map(Enum::name)
			.collect(Collectors.joining(" or "))));
		return null;
	}

	/**
	 * Reports unknown fields, unreadable fields and the errors the service found, all together.
	 * A field that could not be read is null for the service, so its error there is left out.
	 */
	public void throwIfInvalid(List<InvalidField> serviceErrors) {
		List<InvalidField> all = new ArrayList<>(this.errors);
		Set<String> unreadable = this.errors.stream().map(InvalidField::field).collect(Collectors.toSet());
		serviceErrors.stream().filter((error) -> !unreadable.contains(error.field())).forEach(all::add);
		for (String field : this.body.propertyNames()) {
			if (!this.knownFields.contains(field)) {
				all.add(new InvalidField(field, "is not a known field"));
			}
		}
		if (!all.isEmpty()) {
			throw new ValidationException(all);
		}
	}

	private JsonNode value(String field) {
		this.knownFields.add(field);
		JsonNode value = this.body.get(field);
		return (value == null || value.isNull()) ? null : value;
	}

}
