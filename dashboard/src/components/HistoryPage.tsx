"use client";

import { type ReactNode, useRef } from "react";
import type { DaySummary } from "@/lib/api";
import { addDays, FIRST_DAY, mondayOf } from "@/lib/dates";
import { formatDate, formatNumber, formatTime, formatWeekday } from "@/lib/format";
import { dayHref, historyAddress, type Week, weekHref } from "@/lib/history";
import { useHistoryDay, useWeek } from "@/lib/useHistory";
import { useSearch } from "@/lib/useSearch";
import { DataTime } from "./DataTime";
import { DayScreen } from "./DayScreen";
import styles from "./HistoryPage.module.css";
import { Macro } from "./Nutrients";
import { Screen } from "./Screen";
import type { PageProps } from "./Today";

/** Earlier days, see "History page" in docs/ARCHITECTURE.md. The address says which week or day. */
export function HistoryPage({ focusHeading, onUnauthorized }: PageProps) {
  const search = useSearch();
  if (search === null) {
    return <WithoutData focusHeading={focusHeading} loading />;
  }
  const address = historyAddress(search);
  if (address === null) {
    return (
      <WithoutData focusHeading={focusHeading}>
        <WayBack text="This address is not valid." />
      </WithoutData>
    );
  }
  const props = { day: address.day, focusHeading, onUnauthorized };
  return address.show === "day" ? <DayPage {...props} day={address.day} /> : <WeekPage {...props} />;
}

function WithoutData(props: { focusHeading: boolean; loading?: boolean; children?: ReactNode }) {
  const { focusHeading, loading = false, children } = props;
  const heading = useRef<HTMLHeadingElement>(null);
  return (
    <Screen
      page="history"
      heading={heading}
      focusHeading={focusHeading}
      // Keeps the space, so that the heading does not move when the week arrives.
      subtitle={null}
      loading={loading}
      hasData={!loading}
      error={null}
      oldDataText=""
      onRetry={() => {}}
    >
      {children}
    </Screen>
  );
}

function WayBack({ text }: { text: string }) {
  return (
    <div className={`card ${styles.wayBack}`}>
      <p>{text}</p>
      <a className="button" href="/history">
        Go to the current week
      </a>
    </div>
  );
}

interface DayPageProps {
  day: string;
  focusHeading: boolean;
  onUnauthorized: (dataWasShown: boolean) => void;
}

function DayPage({ day, focusHeading, onUnauthorized }: DayPageProps) {
  const { today, ...loaded } = useHistoryDay(day, onUnauthorized);
  return (
    <DayScreen
      page="history"
      loaded={loaded}
      focusHeading={focusHeading}
      title={formatDate(day)}
      subtitle={formatWeekday(day)}
      links={today && <DayLinks day={day} today={today} />}
    />
  );
}

/** Never to a day or a week after today. */
function DayLinks({ day, today }: { day: string; today: string }) {
  const [before, after] = [addDays(day, -1), addDays(day, 1)];
  return (
    <nav className={styles.links} aria-label="Days">
      {before >= FIRST_DAY && before <= today && (
        <a className="button" href={dayHref(before, today)}>
          Previous day
        </a>
      )}
      <a className="button" href={weekHref(mondayOf(day < today ? day : today))}>
        Week
      </a>
      {after <= today && (
        <a className="button" href={dayHref(after, today)}>
          Next day
        </a>
      )}
    </nav>
  );
}

function WeekPage({ day, focusHeading, onUnauthorized }: Omit<DayPageProps, "day"> & { day: string | null }) {
  const { data: week, error, loading, refresh } = useWeek(day, onUnauthorized);
  const heading = useRef<HTMLHeadingElement>(null);
  return (
    <Screen
      page="history"
      heading={heading}
      focusHeading={focusHeading}
      subtitle={week && <WeekName week={week} />}
      loading={loading}
      hasData={week !== null}
      error={error}
      oldDataText={`You see old data from ${week && formatTime(week.updatedAt, week.timezone)}.`}
      onRetry={refresh}
    >
      {week && (
        <>
          {week.monday > week.today ? (
            <WayBack text="This week has not started yet." />
          ) : (
            <>
              <WeekLinks week={week} />
              <ul className={styles.list}>
                {week.days.toReversed().map((summary) => (
                  <DayItem key={summary.date} day={summary} today={week.today} />
                ))}
              </ul>
            </>
          )}
          <DataTime data={week} isOld={error !== null} loading={loading} onRefresh={refresh} />
        </>
      )}
    </Screen>
  );
}

function WeekName({ week: { monday, today } }: { week: Week }) {
  const sunday = addDays(monday, 6);
  return (
    <>
      {monday === mondayOf(today) && "This week: "}
      <time dateTime={monday}>{formatDate(monday)}</time> – <time dateTime={sunday}>{formatDate(sunday)}</time>
    </>
  );
}

function WeekLinks({ week: { monday, today } }: { week: Week }) {
  const next = addDays(monday, 7);
  return (
    <nav className={styles.links} aria-label="Weeks">
      {monday > FIRST_DAY && (
        <a className="button" href={weekHref(addDays(monday, -7))}>
          Previous week
        </a>
      )}
      {next <= today && (
        <a className="button" href={weekHref(next)}>
          Next week
        </a>
      )}
    </nav>
  );
}

function DayItem({ day, today }: { day: DaySummary; today: string }) {
  const { date, kcal, protein, entryCount, estimatedCount } = day;
  return (
    <li className={`card ${styles.item}`}>
      <div className={styles.row}>
        <h2>
          <a className={styles.day} href={dayHref(date, today)}>
            {formatWeekday(date)} <time dateTime={date}>{formatDate(date)}</time>
          </a>
        </h2>
        {date === today && <span className="chip">Today</span>}
      </div>
      {entryCount === 0 ? (
        <p className="muted">Nothing is logged.</p>
      ) : (
        <>
          <Macro name="Energy" value={kcal} unit="kcal" />
          <div className={styles.row}>
            <p className="muted">
              Protein {formatNumber(protein.consumed)}
              {protein.target !== null && ` of ${formatNumber(protein.target)}`} g
            </p>
            {estimatedCount > 0 && (
              <span className="chip">
                {formatNumber(estimatedCount)} {estimatedCount === 1 ? "estimate" : "estimates"}
              </span>
            )}
          </div>
        </>
      )}
    </li>
  );
}
