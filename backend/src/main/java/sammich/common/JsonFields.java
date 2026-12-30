package sammich.common;

import java.io.InputStream;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

import tools.jackson.core.exc.JacksonIOException;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.DeserializationFeature;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.node.JsonNodeFactory;

/**
 * Reads the fields of a JSON request body, or of the arguments of an MCP tool, and collects every error. Binding the body directly to
 * a class would stop at the first one. Read all fields, then call {@link #throwIfInvalid} on the
 * body itself. It includes the errors of nested objects, with paths such as items[0].amount.
 */
public final class JsonFields {

	private final JsonNode body;

	private final Set<String> knownFields = new HashSet<>();

	/** Prefix of the field names, empty for the body itself. */
	private final String path;

	/** Shared by the body and all nested objects. */
	private final List<InvalidField> errors;

	private final List<JsonFields> nested = new ArrayList<>();

	private JsonFields(JsonNode body, String path, List<InvalidField> errors) {
		this.body = body;
		this.path = path;
		this.errors = errors;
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
		return new JsonFields(node, "", new ArrayList<>());
	}

	/** For a body that was already read. It must be an object with exact numbers. */
	public static JsonFields of(JsonNode body) {
		return new JsonFields(body, "", new ArrayList<>());
	}

	/** Returns null if the field is missing, null or not a text. */
	public String text(String field) {
		JsonNode value = value(field);
		if (value == null) {
			return null;
		}
		if (!value.isString()) {
			addError(field, "must be a text");
			return null;
		}
		return value.stringValue();
	}

	/** Returns null if the field is missing, null or neither true nor false. */
	public Boolean bool(String field) {
		JsonNode value = value(field);
		if (value == null) {
			return null;
		}
		if (!value.isBoolean()) {
			addError(field, "must be true or false");
			return null;
		}
		return value.booleanValue();
	}

	/** Returns null if the field is missing, null or not a number. */
	public BigDecimal number(String field) {
		JsonNode value = value(field);
		if (value == null) {
			return null;
		}
		if (!value.isNumber()) {
			addError(field, "must be a number");
			return null;
		}
		return value.decimalValue();
	}

	/** Returns null if the field is missing, null or not a whole number. 5.0 counts as one. */
	public Integer integer(String field) {
		JsonNode value = value(field);
		if (value == null) {
			return null;
		}
		if (value.isNumber()) {
			try {
				// Rejects numbers such as 1e1000000000 without expanding them.
				return value.decimalValue().intValueExact();
			}
			catch (ArithmeticException ex) {
				// Reported below.
			}
		}
		addError(field, "must be a whole number");
		return null;
	}

	/** Returns null if the field is missing, null or not the exact name of a constant. */
	public <E extends Enum<E>> E constant(String field, Class<E> type) {
		return constant(field, EnumSet.allOf(type));
	}

	/** Like {@link #constant(String, Class)}, but accepts only some of the constants. */
	public <E extends Enum<E>> E constant(String field, Set<E> allowed) {
		JsonNode value = value(field);
		if (value == null) {
			return null;
		}
		for (E constant : allowed) {
			if (value.isString() && constant.name().equals(value.stringValue())) {
				return constant;
			}
		}
		addError(field, "must be " + allowed.stream().map(Enum::name).collect(Collectors.joining(" or ")));
		return null;
	}

	/** Returns null if the field is missing, null or not a UUID in its usual form. */
	public UUID uuid(String field) {
		JsonNode value = value(field);
		if (value == null) {
			return null;
		}
		if (value.isString()) {
			try {
				UUID uuid = UUID.fromString(value.stringValue());
				// Java also reads shortened forms such as 1-1-1-1-1.
				if (uuid.toString().equalsIgnoreCase(value.stringValue())) {
					return uuid;
				}
			}
			catch (IllegalArgumentException ex) {
				// Reported below.
			}
		}
		addError(field, "must be a UUID");
		return null;
	}

	/**
	 * Returns null if the field is missing or null. If it is not an object, the result has no
	 * fields, so that callers can still tell it from a missing one.
	 */
	public JsonFields object(String field) {
		JsonNode value = value(field);
		return (value != null) ? nested(field, value) : null;
	}

	/**
	 * Returns null if the field is missing, null or not an array. An element that is not an object
	 * has no fields in the result.
	 */
	public List<JsonFields> objects(String field) {
		JsonNode value = value(field);
		if (value == null) {
			return null;
		}
		if (!value.isArray()) {
			addError(field, "must be an array");
			return null;
		}
		List<JsonFields> objects = new ArrayList<>();
		for (JsonNode element : value.values()) {
			objects.add(nested(field + "[" + objects.size() + "]", element));
		}
		return objects;
	}

	/** Tells whether a field read so far has a wrong type, so it is null although it was sent. */
	public boolean hasUnreadableFields() {
		return !this.errors.isEmpty();
	}

	/**
	 * Reports unknown fields, unreadable fields and the errors the service found, all together.
	 * A field that could not be read is null for the service, so errors about it or a field inside
	 * it are left out there.
	 */
	public void throwIfInvalid(List<InvalidField> serviceErrors) {
		List<InvalidField> all = new ArrayList<>(this.errors);
		Set<String> unreadable = this.errors.stream().map(InvalidField::field).collect(Collectors.toSet());
		serviceErrors.stream().filter((error) -> !isInside(error.field(), unreadable)).forEach(all::add);
		addUnknownFields(all);
		if (!all.isEmpty()) {
			throw new ValidationException(all);
		}
	}

	/** Looks for the field and everything around it: items[0].amount, then items[0], then items. */
	private static boolean isInside(String field, Set<String> unreadable) {
		String current = field;
		while (current != null) {
			if (unreadable.contains(current)) {
				return true;
			}
			int end = Math.max(current.lastIndexOf('.'), current.lastIndexOf('['));
			current = (end > 0) ? current.substring(0, end) : null;
		}
		return false;
	}

	private void addUnknownFields(List<InvalidField> all) {
		for (String field : this.body.propertyNames()) {
			if (!this.knownFields.contains(field)) {
				all.add(new InvalidField(this.path + field, "is not a known field"));
			}
		}
		this.nested.forEach((object) -> object.addUnknownFields(all));
	}

	private void addError(String field, String message) {
		this.errors.add(new InvalidField(this.path + field, message));
	}

	private JsonFields nested(String field, JsonNode value) {
		JsonNode object = value;
		if (!value.isObject()) {
			addError(field, "must be an object");
			object = JsonNodeFactory.instance.objectNode();
		}
		JsonFields fields = new JsonFields(object, this.path + field + ".", this.errors);
		this.nested.add(fields);
		return fields;
	}

	private JsonNode value(String field) {
		this.knownFields.add(field);
		JsonNode value = this.body.get(field);
		return (value == null || value.isNull()) ? null : value;
	}

}
