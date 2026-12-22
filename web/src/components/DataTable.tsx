import { useMemo, useState, type ReactNode } from 'react'
import { EmptyState } from './ui'

export interface Column<T> {
  key: string
  header: string
  /** Valeur brute utilisée pour le tri ; retourne la valeur affichée par défaut. */
  sortValue?: (row: T) => string | number
  render: (row: T) => ReactNode
  align?: 'left' | 'right' | 'center'
  className?: string
  /** Colonnes masquées sur petits écrans. */
  hideOnMobile?: boolean
}

export interface DataTableProps<T> {
  rows: T[]
  columns: Column<T>[]
  rowKey: (row: T) => string
  /** Filtre plein texte sur ces extracteurs. */
  searchable?: (row: T) => string
  searchPlaceholder?: string
  pageSize?: number
  emptyMessage?: string
  onRowClick?: (row: T) => void
  toolbar?: ReactNode
}

type Direction = 'asc' | 'desc'

export function DataTable<T>({
  rows,
  columns,
  rowKey,
  searchable,
  searchPlaceholder = 'Rechercher…',
  pageSize = 10,
  emptyMessage = 'Aucune donnée.',
  onRowClick,
  toolbar,
}: DataTableProps<T>) {
  const [search, setSearch] = useState('')
  const [sort, setSort] = useState<{ key: string; direction: Direction } | null>(null)
  const [page, setPage] = useState(0)

  const filtered = useMemo(() => {
    const needle = search.trim().toLowerCase()
    if (!needle || !searchable) return rows
    return rows.filter((row) => searchable(row).toLowerCase().includes(needle))
  }, [rows, search, searchable])

  const sorted = useMemo(() => {
    if (!sort) return filtered
    const column = columns.find((c) => c.key === sort.key)
    const extract = column?.sortValue ?? (column?.render as unknown as (row: T) => string | number)
    if (!extract) return filtered
    const factor = sort.direction === 'asc' ? 1 : -1
    return filtered.slice().sort((a, b) => {
      const left = extract(a)
      const right = extract(b)
      if (typeof left === 'number' && typeof right === 'number') return (left - right) * factor
      return String(left).localeCompare(String(right), 'fr') * factor
    })
  }, [filtered, sort, columns])

  const pageCount = Math.max(1, Math.ceil(sorted.length / pageSize))
  const current = Math.min(page, pageCount - 1)
  const visible = sorted.slice(current * pageSize, current * pageSize + pageSize)

  const toggle = (key: string) => {
    setPage(0)
    setSort((previous) =>
      previous?.key === key
        ? { key, direction: previous.direction === 'asc' ? 'desc' : 'asc' }
        : { key, direction: 'asc' },
    )
  }

  return (
    <div className="space-y-3">
      {(searchable || toolbar) && (
        <div className="flex flex-wrap items-center justify-between gap-2">
          {searchable ? (
            <input
              className="input max-w-xs"
              value={search}
              onChange={(event) => {
                setSearch(event.target.value)
                setPage(0)
              }}
              placeholder={searchPlaceholder}
              aria-label={searchPlaceholder}
            />
          ) : (
            <span />
          )}
          {toolbar}
        </div>
      )}

      {sorted.length === 0 ? (
        <EmptyState message={emptyMessage} />
      ) : (
        <div className="-mx-1 overflow-x-auto">
          <table className="w-full min-w-full text-left text-sm">
            <thead>
              <tr className="border-b border-slate-200 text-xs uppercase tracking-wide text-slate-500">
                {columns.map((column) => (
                  <th
                    key={column.key}
                    scope="col"
                    className={`whitespace-nowrap py-2 pr-3 font-medium ${column.hideOnMobile ? 'hidden sm:table-cell' : ''} ${
                      column.align === 'right' ? 'text-right' : column.align === 'center' ? 'text-center' : ''
                    }`}
                  >
                    <button
                      type="button"
                      className="inline-flex items-center gap-1 hover:text-slate-700"
                      onClick={() => toggle(column.key)}
                    >
                      {column.header}
                      {sort?.key === column.key && <span aria-hidden="true">{sort.direction === 'asc' ? '▲' : '▼'}</span>}
                    </button>
                  </th>
                ))}
              </tr>
            </thead>
            <tbody className="divide-y divide-slate-100">
              {visible.map((row) => (
                <tr
                  key={rowKey(row)}
                  className={onRowClick ? 'cursor-pointer hover:bg-slate-50' : undefined}
                  onClick={onRowClick ? () => onRowClick(row) : undefined}
                >
                  {columns.map((column) => (
                    <td
                      key={column.key}
                      className={`py-2.5 pr-3 align-middle text-slate-600 ${column.hideOnMobile ? 'hidden sm:table-cell' : ''} ${
                        column.align === 'right' ? 'text-right' : column.align === 'center' ? 'text-center' : ''
                      } ${column.className ?? ''}`}
                    >
                      {column.render(row)}
                    </td>
                  ))}
                </tr>
              ))}
            </tbody>
          </table>
        </div>
      )}

      {pageCount > 1 && (
        <div className="flex items-center justify-between text-xs text-slate-500">
          <span>
            {current * pageSize + 1}–{Math.min(sorted.length, (current + 1) * pageSize)} sur {sorted.length}
          </span>
          <div className="flex items-center gap-2">
            <button type="button" className="btn-ghost px-2 py-1" disabled={current === 0} onClick={() => setPage(current - 1)}>
              Précédent
            </button>
            <span>
              {current + 1} / {pageCount}
            </span>
            <button
              type="button"
              className="btn-ghost px-2 py-1"
              disabled={current >= pageCount - 1}
              onClick={() => setPage(current + 1)}
            >
              Suivant
            </button>
          </div>
        </div>
      )}
    </div>
  )
}
