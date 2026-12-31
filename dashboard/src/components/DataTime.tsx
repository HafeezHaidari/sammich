import type { DaySummary } from "@/lib/api";
import { formatTime, isOtherTimezone } from "@/lib/format";
import styles from "./DataTime.module.css";

interface Props {
  /** When and in which timezone the server calculated the data. */
  data: Pick<DaySummary, "updatedAt" | "timezone">;
  isOld: boolean;
  loading: boolean;
  onRefresh: () => void;
}

/** The end of a screen with values: the time of the data, and the button to load them again. */
export function DataTime({ data: { updatedAt, timezone }, isOld, loading, onRefresh }: Props) {
  return (
    <footer className={styles.footer}>
      <p>
        {isOld && <strong className={styles.old}>Old data</strong>} As of{" "}
        <time dateTime={updatedAt}>{formatTime(updatedAt, timezone)}</time>
        {isOtherTimezone(timezone, updatedAt) && ` (times in ${timezone})`}
      </p>
      <button type="button" aria-disabled={loading} onClick={onRefresh}>
        {loading ? "Refreshing …" : "Refresh"}
      </button>
    </footer>
  );
}
