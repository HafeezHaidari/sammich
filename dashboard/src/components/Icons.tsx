import type { ReactNode } from "react";

/** Icons have the colour of the text around them. Whatever they mean is always there as text too. */
function Icon({ className, children }: { className?: string; children: ReactNode }) {
  return (
    <svg
      className={className ? `icon ${className}` : "icon"}
      viewBox="0 0 24 24"
      fill="none"
      stroke="currentColor"
      strokeWidth="2"
      strokeLinecap="round"
      strokeLinejoin="round"
      aria-hidden="true"
    >
      {children}
    </svg>
  );
}

interface Props {
  className?: string;
}

export const TodayIcon = (props: Props) => (
  <Icon {...props}>
    <path fill="currentColor" d="M4.5 10.5 12 4.5l7.5 6V19a1 1 0 0 1-1 1H15v-5.5H9V20H5.5a1 1 0 0 1-1-1z" />
  </Icon>
);

export const HistoryIcon = (props: Props) => (
  <Icon {...props}>
    <rect x="4" y="5.5" width="16" height="14.5" rx="2" />
    <path d="M4 10.5h16M8.5 3v4M15.5 3v4M8.5 15h7" />
  </Icon>
);

export const TargetsIcon = (props: Props) => (
  <Icon {...props}>
    <circle cx="12" cy="12" r="9" />
    <circle cx="12" cy="12" r="4.75" />
    <path d="M12 12h.01" />
  </Icon>
);

export const TokensIcon = (props: Props) => (
  <Icon {...props}>
    <circle cx="8" cy="16" r="4.5" />
    <path d="M11.2 12.8 20 4M16 8l3 3" />
  </Icon>
);

export const LockIcon = (props: Props) => (
  <Icon {...props}>
    <rect x="5" y="10" width="14" height="10.5" rx="2" />
    <path d="M8 10V7.5a4 4 0 0 1 8 0V10M12 15.2h.01" />
  </Icon>
);

/** Crossed out while the password can be read. */
export const EyeIcon = ({ crossed, ...props }: Props & { crossed: boolean }) => (
  <Icon {...props}>
    <path d="M2.5 12S6 5.5 12 5.5 21.5 12 21.5 12 18 18.5 12 18.5 2.5 12 2.5 12z" />
    <circle cx="12" cy="12" r="3" />
    {crossed && <path d="m4 4 16 16" />}
  </Icon>
);

export const ArrowIcon = (props: Props) => (
  <Icon {...props}>
    <path d="M5 12h14M13 6l6 6-6 6" />
  </Icon>
);

export const WarningIcon = (props: Props) => (
  <Icon {...props}>
    <path d="M12 4 21.5 20h-19zM12 10v4.5M12 17.2h.01" />
  </Icon>
);

export const CaloriesIcon = (props: Props) => (
  <Icon {...props}>
    <path d="M12.5 3c.3 3.7 5.5 5.6 5.5 11.2a6 6 0 0 1-12 0c0-2.4 1.3-4.1 2.6-5.2.2 1.6.8 2.5 1.8 2.9C10.1 8.7 10.8 5.5 12.5 3z" />
  </Icon>
);

export const ProteinIcon = (props: Props) => (
  <Icon {...props}>
    <path d="M12 3.5c3.5 0 6.5 5.2 6.5 9.7a6.5 6.5 0 0 1-13 0c0-4.5 3-9.7 6.5-9.7z" />
    <circle cx="12" cy="13.5" r="2.25" />
  </Icon>
);

export const CarbsIcon = (props: Props) => (
  <Icon {...props}>
    <path d="M12 21V8M12 8c-2-1.5-2-3.5 0-5.5 2 2 2 4 0 5.5zM12 13.5c-3.5 0-5-1.5-5-4.5 3.3 0 5 1.5 5 4.5zM12 13.5c3.5 0 5-1.5 5-4.5-3.3 0-5 1.5-5 4.5zM12 19c-3.5 0-5-1.5-5-4.5 3.3 0 5 1.5 5 4.5zM12 19c3.5 0 5-1.5 5-4.5-3.3 0-5 1.5-5 4.5z" />
  </Icon>
);

export const FatIcon = (props: Props) => (
  <Icon {...props}>
    <path d="M12 3.5s6 6.3 6 10.9a6 6 0 0 1-12 0C6 9.8 12 3.5 12 3.5z" />
  </Icon>
);
