package sammich.meal;

import java.util.List;

import com.fasterxml.jackson.annotation.JsonUnwrapped;

/** A day summary plus its entries. In JSON both are on the same level. */
public record Day(@JsonUnwrapped DaySummary summary, List<Entry> entries) {
}
