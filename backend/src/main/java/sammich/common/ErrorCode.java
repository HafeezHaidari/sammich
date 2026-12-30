package sammich.common;

/** Error codes shared by REST and MCP, see "Errors" in docs/ARCHITECTURE.md. */
public enum ErrorCode {

	VALIDATION_FAILED, NOT_FOUND, REQUEST_NOT_SUPPORTED, DUPLICATE_PRODUCT, IDEMPOTENCY_CONFLICT, INTERNAL_ERROR

}
