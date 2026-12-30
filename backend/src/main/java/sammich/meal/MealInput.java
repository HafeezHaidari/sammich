package sammich.meal;

import java.util.List;

/**
 * Unchecked log request as sent by a client.
 *
 * @param idempotencyKey null if a retry does not have to be recognised
 * @param eatenAt ISO 8601 date and time, with or without offset, or null for now
 */
public record MealInput(String idempotencyKey, String eatenAt, List<ItemInput> items) {
}
