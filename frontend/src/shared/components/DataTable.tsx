import type { ReactNode } from 'react'
import {
  type ColumnDef,
  flexRender,
  type RowData,
  tableFeatures,
  useTable,
} from '@tanstack/react-table'
import { ChevronLeft, ChevronRight } from 'lucide-react'
import { Button } from '@/components/ui/button'
import { Card } from '@/components/ui/card'
import { Skeleton } from '@/components/ui/skeleton'
import {
  Table,
  TableBody,
  TableCell,
  TableHead,
  TableHeader,
  TableRow,
} from '@/components/ui/table'
import { cn } from '@/lib/utils'

const baseFeatures = tableFeatures({})

export type DataTableColumn<TData extends RowData> = ColumnDef<
  typeof baseFeatures,
  TData
>

export interface PaginationState {
  page: number
  size: number
  total: number
}

interface DataTableProps<TData extends RowData> {
  columns: DataTableColumn<TData>[]
  data: TData[]
  isLoading?: boolean
  pagination?: PaginationState
  onPageChange?: (nextPage: number) => void
  emptyState?: ReactNode
}

export function DataTable<TData extends RowData>({
  columns,
  data,
  isLoading = false,
  pagination,
  onPageChange,
  emptyState,
}: DataTableProps<TData>) {
  const table = useTable<typeof baseFeatures, TData>({
    features: baseFeatures,
    columns,
    data,
  })

  if (!isLoading && data.length === 0 && emptyState) {
    return <>{emptyState}</>
  }

  const totalPages =
    pagination && pagination.size > 0
      ? Math.max(1, Math.ceil(pagination.total / pagination.size))
      : 1

  return (
    <Card className="gap-4 p-6">
      <Table>
        <TableHeader>
          {table.getHeaderGroups().map((headerGroup) => (
            <TableRow key={headerGroup.id} className="h-10 hover:bg-transparent">
              {headerGroup.headers.map((header) => {
                const isNumeric = (
                  header.column.columnDef.meta as { numeric?: boolean } | undefined
                )?.numeric
                return (
                  <TableHead
                    key={header.id}
                    className={cn(isNumeric && 'text-right')}
                  >
                    {header.isPlaceholder
                      ? null
                      : flexRender(
                          header.column.columnDef.header,
                          header.getContext(),
                        )}
                  </TableHead>
                )
              })}
            </TableRow>
          ))}
        </TableHeader>
        <TableBody>
          {isLoading ? (
            Array.from({ length: 5 }).map((_, rowIndex) => (
              <TableRow key={`skeleton-${rowIndex}`} className="hover:bg-transparent">
                {columns.map((_, colIndex) => (
                  <TableCell key={`skeleton-cell-${colIndex}`}>
                    <Skeleton className="h-5 w-full rounded-xl bg-muted" />
                  </TableCell>
                ))}
              </TableRow>
            ))
          ) : (
            table.getRowModel().rows.map((row) => (
              <TableRow key={row.id}>
                {row.getAllCells().map((cell) => {
                  const isNumeric = (
                    cell.column.columnDef.meta as { numeric?: boolean } | undefined
                  )?.numeric
                  return (
                    <TableCell
                      key={cell.id}
                      className={cn(isNumeric && 'text-right tabular-nums')}
                    >
                      {flexRender(cell.column.columnDef.cell, cell.getContext())}
                    </TableCell>
                  )
                })}
              </TableRow>
            ))
          )}
        </TableBody>
      </Table>

      {pagination && onPageChange && pagination.total > 0 && (
        <div className="flex flex-col items-center justify-between gap-3 border-t border-border/60 pt-4 text-[13px] text-muted-foreground sm:flex-row">
          <span className="tabular-nums">
            Page {pagination.page + 1} of {totalPages} · {pagination.total} total
          </span>
          <div className="flex items-center gap-2">
            <Button
              variant="outline"
              size="icon"
              disabled={pagination.page <= 0 || isLoading}
              onClick={() => onPageChange(pagination.page - 1)}
              aria-label="Previous page"
            >
              <ChevronLeft className="size-4" aria-hidden="true" />
            </Button>
            <Button
              variant="outline"
              size="icon"
              disabled={pagination.page + 1 >= totalPages || isLoading}
              onClick={() => onPageChange(pagination.page + 1)}
              aria-label="Next page"
            >
              <ChevronRight className="size-4" aria-hidden="true" />
            </Button>
          </div>
        </div>
      )}
    </Card>
  )
}
