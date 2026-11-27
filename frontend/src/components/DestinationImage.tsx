import { useState } from 'react'
import { cx } from './ui'

function hue(name: string): number {
  let h = 0
  for (const ch of name) h = (h * 31 + ch.charCodeAt(0)) % 360
  return h
}

/**
 * Destination photo with an offline-safe fallback: if the URL is missing or fails to load (offline, blocked,
 * removed), a clean gradient card with the destination name is shown instead of a broken-image icon.
 * Size it with `className` (for example "h-40 w-full").
 */
export default function DestinationImage({
  src,
  name,
  subtitle,
  className,
}: {
  src?: string | null
  name: string
  subtitle?: string
  className?: string
}) {
  const [failedSrc, setFailedSrc] = useState<string | null>(null)
  const failed = !src || failedSrc === src

  if (failed) {
    const h = hue(name)
    return (
      <div
        role="img"
        aria-label={`${name} (photo unavailable)`}
        data-fallback="true"
        className={cx('flex flex-col items-start justify-end overflow-hidden p-3 text-white', className)}
        style={{ backgroundImage: `linear-gradient(135deg, hsl(${h} 65% 38%), hsl(${(h + 48) % 360} 70% 28%))` }}
      >
        <span className="text-lg font-semibold leading-tight drop-shadow">{name}</span>
        {subtitle && <span className="text-xs text-white/80">{subtitle}</span>}
      </div>
    )
  }
  return (
    <img
      src={src}
      alt={name}
      loading="lazy"
      referrerPolicy="no-referrer"
      onError={() => setFailedSrc(src)}
      className={cx('object-cover', className)}
    />
  )
}
