import { useId } from "react";

export function Logo({ size = 24 }: { size?: number }) {
  // one gradient per copy: a gradient inside a hidden copy (the sidebar on phones) paints nothing
  const fill = useId();
  return (
    <svg width={size} height={size} viewBox="0 0 22 22" fill="none" xmlns="http://www.w3.org/2000/svg" aria-hidden="true">
      <defs>
        <linearGradient id={fill} x1="0" y1="0" x2="22" y2="22" gradientUnits="userSpaceOnUse">
          <stop stopColor="#0f8fa8" />
          <stop offset="0.55" stopColor="#1f5fe0" />
          <stop offset="1" stopColor="#153fa3" />
        </linearGradient>
      </defs>
      <rect width="22" height="22" rx="6.5" fill={`url(#${fill})`} />
      <path
        d="M5.5 14.75L9 10.75L12 13.25L16.5 7.75"
        stroke="white"
        strokeWidth="1.6"
        strokeLinecap="round"
        strokeLinejoin="round"
      />
      <circle cx="16.5" cy="7.75" r="1.25" fill="white" />
    </svg>
  );
}
