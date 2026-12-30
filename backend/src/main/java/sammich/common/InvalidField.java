package sammich.common;

/**
 * One broken rule. The message may name fields and limits, but never contains the rejected value.
 *
 * @param field the field, or null for a rule about several fields
 */
public record InvalidField(String field, String message) {
}
