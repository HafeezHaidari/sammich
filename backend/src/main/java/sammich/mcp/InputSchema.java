package sammich.mcp;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import io.modelcontextprotocol.spec.McpSchema.Tool;

/**
 * JSON schema of an object. It only informs the client. The services check the input, so that MCP
 * and REST have the same rules and errors.
 * <p>
 * Many apps pass the schema on to their model unchanged, and some models refuse a tool with a keyword
 * they do not know. So limits and formats are part of the descriptions, and only these keywords are
 * used: type, description, properties, required, additionalProperties, items, enum, minLength,
 * maxLength, and minItems with the value 1.
 */
public final class InputSchema {

	private final Map<String, Object> properties = new LinkedHashMap<>();

	private final List<String> required = new ArrayList<>();

	private InputSchema() {
	}

	public static InputSchema object() {
		return new InputSchema();
	}

	public InputSchema required(String name, Map<String, Object> property) {
		this.required.add(name);
		return optional(name, property);
	}

	public InputSchema optional(String name, Map<String, Object> property) {
		this.properties.put(name, property);
		return this;
	}

	public Tool tool(String name, String title, String description, Hints hints) {
		return Tool.builder(name, toMap())
			.title(title)
			.description(description)
			.annotations(hints.annotations(title))
			.build();
	}

	/** This object as a property of another one. */
	public Map<String, Object> property(String description) {
		Map<String, Object> property = new LinkedHashMap<>();
		property.put("description", description);
		property.putAll(toMap());
		return property;
	}

	public static Map<String, Object> text(String description, int minLength, int maxLength) {
		Map<String, Object> property = property("string", description);
		if (minLength > 0) {
			property.put("minLength", minLength);
		}
		property.put("maxLength", maxLength);
		return property;
	}

	/** A text whose format only the description tells. */
	public static Map<String, Object> text(String description) {
		return property("string", description);
	}

	public static Map<String, Object> uuid(String description) {
		return property("string", description + " A UUID.");
	}

	public static Map<String, Object> constant(String description, Class<? extends Enum<?>> type) {
		Map<String, Object> property = property("string", description);
		property.put("enum", List.of(type.getEnumConstants()).stream().map(Enum::name).toList());
		return property;
	}

	/** A number from 0. */
	public static Map<String, Object> number(String description) {
		return property("number", description + " At least 0.");
	}

	/** A number from 0 to the maximum. */
	public static Map<String, Object> number(String description, String maximum) {
		return number(description, BigDecimal.ZERO, new BigDecimal(maximum));
	}

	/** A number from the minimum to the maximum. */
	public static Map<String, Object> number(String description, BigDecimal minimum, BigDecimal maximum) {
		return property("number",
				description + " From " + minimum.toPlainString() + " to " + maximum.toPlainString() + ".");
	}

	public static Map<String, Object> positiveNumber(String description) {
		return property("number", description + " Greater than 0.");
	}

	public static Map<String, Object> positiveNumber(String description, String maximum) {
		return property("number", description + " Greater than 0, at most " + maximum + ".");
	}

	/** A whole number whose limits only the description tells. */
	public static Map<String, Object> integer(String description) {
		return property("integer", description);
	}

	public static Map<String, Object> integer(String description, int minimum, int maximum) {
		return property("integer", description + " From " + minimum + " to " + maximum + ".");
	}

	/** At least one element. */
	public static Map<String, Object> array(String description, int maxItems, InputSchema items) {
		Map<String, Object> property = property("array", description + " 1 to " + maxItems + " items.");
		property.put("minItems", 1);
		property.put("items", items.toMap());
		return property;
	}

	private static Map<String, Object> property(String type, String description) {
		Map<String, Object> property = new LinkedHashMap<>();
		property.put("type", type);
		property.put("description", description);
		return property;
	}

	private Map<String, Object> toMap() {
		Map<String, Object> schema = new LinkedHashMap<>();
		schema.put("type", "object");
		schema.put("properties", Collections.unmodifiableMap(this.properties));
		schema.put("required", List.copyOf(this.required));
		schema.put("additionalProperties", false);
		return schema;
	}

}
