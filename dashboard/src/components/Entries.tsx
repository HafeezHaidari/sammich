import { useId } from "react";
import type { Day, Entry } from "@/lib/api";
import { formatNumber, formatTime } from "@/lib/format";
import styles from "./Entries.module.css";

export function Entries({ day, onEdit }: { day: Day; onEdit: (entry: Entry) => void }) {
  return (
    <section className={styles.section} aria-labelledby="meals">
      <h2 id="meals" className={styles.heading}>
        {"Today's meals"}
      </h2>
      {day.entries.length === 0 ? (
        <p className="card">Nothing is logged for today yet.</p>
      ) : (
        <ul className={styles.list}>
          {day.entries.map((entry) => (
            <Item key={entry.id} entry={entry} timezone={day.timezone} onEdit={onEdit} />
          ))}
        </ul>
      )}
    </section>
  );
}

interface ItemProps {
  entry: Entry;
  timezone: string;
  onEdit: (entry: Entry) => void;
}

function Item({ entry, timezone, onEdit }: ItemProps) {
  const id = useId();
  return (
    <li className={`card ${styles.item}`}>
      <div className={styles.row}>
        <div className={styles.title}>
          <p className={styles.name}>
            {/* Names can be in any language and direction. */}
            <bdi id={`${id}-name`}>{entry.name}</bdi>
          </p>
          <p className={styles.detail}>
            <time dateTime={entry.eatenAt}>{formatTime(entry.eatenAt, timezone)}</time>
            {entry.amount !== null && (
              <span>
                {formatNumber(entry.amount)} {entry.basis === "ML" ? "ml" : "g"}
              </span>
            )}
            {entry.estimated && <span className={`chip ${styles.estimate}`}>Estimate</span>}
          </p>
        </div>
        <p className={styles.kcal}>{formatNumber(entry.kcal)} kcal</p>
      </div>
      <div className={styles.row}>
        <p className={styles.macros}>
          <span>Protein {formatNumber(entry.protein)} g</span>
          <span>Carbs {formatNumber(entry.carbs)} g</span>
          <span>Fat {formatNumber(entry.fat)} g</span>
        </p>
        <button
          type="button"
          id={`${id}-edit`}
          aria-labelledby={`${id}-edit ${id}-name`}
          onClick={(event) => {
            // Safari does not focus a clicked button, so the focus could not return to it.
            event.currentTarget.focus();
            onEdit(entry);
          }}
        >
          Edit
        </button>
      </div>
    </li>
  );
}
