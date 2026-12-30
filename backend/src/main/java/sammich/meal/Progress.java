package sammich.meal;

import java.math.BigDecimal;

/** Rounded consumption compared with its target. The last three values are null without a target. */
public record Progress(BigDecimal consumed, BigDecimal target, BigDecimal remaining, BigDecimal percent) {
}
