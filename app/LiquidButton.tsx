import type { ButtonHTMLAttributes, ReactNode } from 'react';

type Props = ButtonHTMLAttributes<HTMLButtonElement> & { busy?: boolean; icon?: 'globe' | 'print'; children: ReactNode };

function Icon({ kind }: { kind: 'globe' | 'print' }) {
  return (
    <svg viewBox="0 0 24 24" width="18" height="18" aria-hidden="true">
      <defs>
        <linearGradient id={`metal-${kind}`} x1="0" y1="0" x2="0" y2="1">
          <stop offset="0" stopColor="#ffffff" />
          <stop offset="0.55" stopColor="#c9ccd3" />
          <stop offset="1" stopColor="#8d929c" />
        </linearGradient>
      </defs>
      {kind === 'globe' ? (
        <g fill="none" stroke={`url(#metal-${kind})`} strokeWidth="2" strokeLinecap="round">
          <circle cx="12" cy="12" r="8.5" />
          <path d="M3.5 12h17M12 3.5c2.6 2.4 3.8 5.3 3.8 8.5s-1.2 6.1-3.8 8.5M12 3.5C9.4 5.9 8.2 8.8 8.2 12s1.2 6.1 3.8 8.5" />
        </g>
      ) : (
        <g fill={`url(#metal-${kind})`}>
          <path d="M7 3h10v5H7z" />
          <path d="M4 9.5h16a1.5 1.5 0 0 1 1.5 1.5v6H17v4H7v-4H2.5v-6A1.5 1.5 0 0 1 4 9.5zm4.5 6v4h7v-4z" />
        </g>
      )}
    </svg>
  );
}

export default function LiquidButton({ busy = false, icon = 'globe', className = '', children, ...props }: Props) {
  return (
    <button {...props} className={`liquid ${busy ? 'busy' : ''} ${className}`.trim()}>
      <span className="liquid-glow" aria-hidden="true" />
      <span className="liquid-ring" aria-hidden="true" />
      <span className="liquid-ring liquid-ring-back" aria-hidden="true" />
      <span className="liquid-orb" aria-hidden="true">
        <span className="liquid-core"><Icon kind={icon} /></span>
      </span>
      <span className="liquid-label">{children}</span>
    </button>
  );
}
