package sammich.mcp;

import io.modelcontextprotocol.spec.McpSchema.ToolAnnotations;

/** What a client may assume about a tool, for example to decide whether it asks for confirmation. */
public enum Hints {

	READ_ONLY(true, false, false, false),

	/** For a tool that asks a server on the internet. All others reach nothing outside of this application. */
	READ_ONLY_OPEN_WORLD(true, false, false, true),

	ADDS_DATA(false, false, false, false), DESTRUCTIVE(false, true, false, false),
	DESTRUCTIVE_IDEMPOTENT(false, true, true, false);

	private final boolean readOnly;

	private final boolean destructive;

	private final boolean idempotent;

	private final boolean openWorld;

	Hints(boolean readOnly, boolean destructive, boolean idempotent, boolean openWorld) {
		this.readOnly = readOnly;
		this.destructive = destructive;
		this.idempotent = idempotent;
		this.openWorld = openWorld;
	}

	ToolAnnotations annotations(String title) {
		return ToolAnnotations.builder()
			.title(title)
			.readOnlyHint(this.readOnly)
			.destructiveHint(this.destructive)
			.idempotentHint(this.idempotent)
			.openWorldHint(this.openWorld)
			.build();
	}

}
