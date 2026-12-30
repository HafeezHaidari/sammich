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

	/** @param format name of a JSON schema format, or null if none fits */
	public static Map<String, Object> text(String description, String format) {
		Map<String, Object> property = property("string", description);
		if (format != null) {
			property.put("format", format);
		}
		return property;
	}

	public static Map<String, Object> constant(String description, Class<? extends Enum<?>> type) {
		Map<String, Object> property = property("string", description);
		property.put("enum", List.of(type.getEnumConstants()).stream().map(Enum::name).toList());
		return property;
	}

	/** A number from 0. */
	public static Map<String, Object> number(String description) {
		Map<String, Object> property = property("number", description);
		property.put("minimum", 0);
		return property;
	}

	/** A number from 0 to the maximum. */
	public static Map<String, Object> number(String description, String maximum) {
		Map<String, Object> property = number(description);
		property.put("maximum", new BigDecimal(maximum));
		return property;
	}

	/** A number from the minimum to the maximum. */
	public static Map<String, Object> number(String description, BigDecimal minimum, BigDecimal maximum) {
		Map<String, Object> property = property("number", description);
		property.put("minimum", minimum);
		property.put("maximum", maximum);
		return property;
	}

	public static Map<String, Object> positiveNumber(String description) {
		Map<String, Object> property = property("number", description);
		property.put("exclusiveMinimum", 0);
		return property;
	}

	public static Map<String, Object> positiveNumber(String description, String maximum) {
		Map<String, Object> property = positiveNumber(description);
		property.put("maximum", new BigDecimal(maximum));
		return property;
	}

	/** A whole number whose limits only the description tells. */
	public static Map<String, Object> integer(String description) {
		return property("integer", description);
	}

	public static Map<String, Object> integer(String description, int minimum, int maximum) {
		Map<String, Object> property = property("integer", description);
		property.put("minimum", minimum);
		property.put("maximum", maximum);
		return property;
	}

	public static Map<String, Object> array(String description, int minItems, int maxItems, InputSchema items) {
		Map<String, Object> property = property("array", description);
		property.put("minItems", minItems);
		property.put("maxItems", maxItems);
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
