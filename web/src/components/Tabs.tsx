import type { ReactNode } from 'react'

export interface Tab {
  id: string
  label: string
  badge?: string | number
}

export function Tabs({
  tabs,
  active,
  onChange,
  children,
}: {
  tabs: Tab[]
  active: string
  onChange: (id: string) => void
  children?: ReactNode
}) {
  return (
    <div className="border-b border-slate-200">
      <div role="tablist" className="-mb-px flex gap-1 overflow-x-auto">
        {tabs.map((tab) => {
          const selected = tab.id === active
          return (
            <button
              key={tab.id}
              role="tab"
              type="button"
              aria-selected={selected}
              onClick={() => onChange(tab.id)}
              className={`inline-flex items-center gap-2 whitespace-nowrap border-b-2 px-3 py-2 text-sm transition ${
                selected
                  ? 'border-olive-600 font-medium text-olive-700'
                  : 'border-transparent text-slate-500 hover:text-slate-700'
              }`}
            >
              {tab.label}
              {tab.badge != null && tab.badge !== 0 && (
                <span className="rounded-full bg-slate-100 px-1.5 py-0.5 text-[11px] font-medium text-slate-600">
                  {tab.badge}
                </span>
              )}
            </button>
          )
        })}
      </div>
      {children && <div className="pt-4">{children}</div>}
    </div>
  )
}
