package sammich.targets;

import java.util.List;

/**
 * All targets in relation to today.
 *
 * @param current the ones that apply today, or null if there are none
 * @param upcoming start after today, the next one first
 * @param history started today or earlier, including the current ones, newest first
 */
public record TargetHistory(Targets current, List<Targets> upcoming, List<Targets> history) {
}
