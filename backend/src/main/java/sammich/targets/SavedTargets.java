package sammich.targets;

import java.util.List;

/** Stored targets and what looks wrong about them. */
public record SavedTargets(Targets targets, List<TargetWarning> warnings) {
}
