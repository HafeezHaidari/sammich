package sammich.mcp;

import io.modelcontextprotocol.spec.McpSchema.ToolAnnotations;

/** What a client may assume about a tool, for example to decide whether it asks for confirmation. */
public enum Hints {

	READ_ONLY(true, false, false), ADDS_DATA(false, false, false), DESTRUCTIVE(false, true, false),
	DESTRUCTIVE_IDEMPOTENT(false, true, true);

	private final boolean readOnly;

	private final boolean destructive;

	private final boolean idempotent;

	Hints(boolean readOnly, boolean destructive, boolean idempotent) {
		this.readOnly = readOnly;
		this.destructive = destructive;
		this.idempotent = idempotent;
	}

	/** No tool reaches anything outside of this application, so openWorldHint is always false. */
	ToolAnnotations annotations(String title) {
		return ToolAnnotations.builder()
			.title(title)
			.readOnlyHint(this.readOnly)
			.destructiveHint(this.destructive)
			.idempotentHint(this.idempotent)
			.openWorldHint(false)
			.build();
	}

}
