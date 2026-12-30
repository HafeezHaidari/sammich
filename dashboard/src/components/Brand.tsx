import styles from "./Brand.module.css";

/** The logo and the name. In the round badge, the logo has two colours, otherwise only the one of the text. */
export function Brand({ plain = false }: { plain?: boolean }) {
  return (
    <p className={plain ? `${styles.brand} ${styles.plain}` : styles.brand}>
      {plain ? (
        <Logo />
      ) : (
        <span className={styles.badge}>
          <Logo />
        </span>
      )}
      Sammich
    </p>
  );
}

/** The shapes of docs/design/aerocal/logo.svg. */
function Logo() {
  return (
    <svg className={styles.logo} viewBox="0 0 24 24" aria-hidden="true">
      <path
        fill="currentColor"
        d="M10.75 2.9a2.8 2.8 0 0 1 2.5 0l7 3.5a1.25 1.25 0 0 1 0 2.24l-7 3.5a2.8 2.8 0 0 1-2.5 0l-7-3.5a1.25 1.25 0 0 1 0-2.24z"
      />
      <g fill="none" stroke="currentColor" strokeLinecap="round" strokeLinejoin="round">
        <path
          className={styles.filling}
          strokeWidth="2"
          d="M3.7 12.2c1.5 0 1.7 1.5 3.2 1.7s1.7 1.6 3.2 1.8c1.3.2 2.5.2 3.8 0 1.5-.2 1.7-1.6 3.2-1.8s1.7-1.7 3.2-1.7"
        />
        <path strokeWidth="2.4" d="M3.9 16.7l6.85 3.42a2.8 2.8 0 0 0 2.5 0l6.85-3.42" />
      </g>
    </svg>
  );
}
