import type { ReactNode } from 'react'

/** Centered card used by the login and register pages. */
export default function AuthShell({ title, subtitle, children }: { title: string; subtitle: string; children: ReactNode }) {
  return (
    <div className="flex min-h-screen items-center justify-center bg-gradient-to-br from-sky-50 to-slate-100 px-4 py-10">
      <div className="w-full max-w-md">
        <div className="mb-6 text-center">
          <span aria-hidden className="mx-auto mb-3 grid h-11 w-11 place-items-center rounded-xl bg-sky-600 text-lg font-bold text-white">T</span>
          <h1 className="text-2xl font-bold text-slate-900">{title}</h1>
          <p className="mt-1 text-sm text-slate-500">{subtitle}</p>
        </div>
        <div className="rounded-2xl border border-slate-200 bg-white p-6 shadow-sm">{children}</div>
      </div>
    </div>
  )
}

/** Demo helpers are available in dev builds, or when a deployment sets VITE_ENABLE_DEMO=true. */
export const DEMO_ENABLED: boolean = import.meta.env.DEV || import.meta.env.VITE_ENABLE_DEMO === 'true'
