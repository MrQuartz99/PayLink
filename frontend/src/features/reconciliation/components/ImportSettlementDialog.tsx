import { useState } from 'react'
import { zodResolver } from '@hookform/resolvers/zod'
import { AlertCircle, FileText, Upload } from 'lucide-react'
import { Controller, useForm, useWatch } from 'react-hook-form'
import { toast } from 'sonner'
import { z } from 'zod'
import { Alert, AlertDescription } from '@/components/ui/alert'
import { Button } from '@/components/ui/button'
import {
  Dialog,
  DialogContent,
  DialogDescription,
  DialogFooter,
  DialogHeader,
  DialogTitle,
} from '@/components/ui/dialog'
import { Input } from '@/components/ui/input'
import {
  Select,
  SelectContent,
  SelectItem,
  SelectTrigger,
  SelectValue,
} from '@/components/ui/select'
import { describedBy, errorMessage } from '@/features/catalog/catalogLabels'
import { FormField } from '@/features/catalog/components/FormField'
import { useImportSettlement } from '@/features/reconciliation/api'
import { todayUtc, yesterdayUtc } from '@/features/reconciliation/reconciliationLabels'
import { ApiError } from '@/shared/api/client'
import type { BillerResponse } from '@/shared/api/types/catalog'
import type { ReconciliationReportDto } from '@/shared/api/types/reconciliation'

const DATE_PATTERN = /^\d{4}-\d{2}-\d{2}$/

function formatBytes(size: number): string {
  if (size < 1024) return `${size} B`
  if (size < 1024 * 1024) return `${(size / 1024).toFixed(1)} KB`
  return `${(size / (1024 * 1024)).toFixed(1)} MB`
}

function buildSchema(today: string) {
  return z.object({
    billerCode: z.string().min(1, 'Choose a biller'),
    businessDate: z
      .string()
      .regex(DATE_PATTERN, 'Choose a business date')
      .refine((value) => value <= today, 'The business date cannot be in the future'),
    file: z
      .instanceof(File, { error: 'Choose a settlement CSV file' })
      .refine((file) => file.size > 0, 'The file is empty'),
  })
}

interface ImportSettlementDialogProps {
  open: boolean
  onOpenChange: (open: boolean) => void
  billers: BillerResponse[]
  onImported: (report: ReconciliationReportDto) => void
}

/** FR-26: upload a biller's settlement CSV for one business date. */
export function ImportSettlementDialog({
  open,
  onOpenChange,
  billers,
  onImported,
}: ImportSettlementDialogProps) {
  return (
    <Dialog open={open} onOpenChange={onOpenChange}>
      <DialogContent>
        {open && (
          <ImportForm billers={billers} onImported={onImported} onClose={() => onOpenChange(false)} />
        )}
      </DialogContent>
    </Dialog>
  )
}

function ImportForm({
  billers,
  onImported,
  onClose,
}: {
  billers: BillerResponse[]
  onImported: (report: ReconciliationReportDto) => void
  onClose: () => void
}) {
  const importSettlement = useImportSettlement()
  const [today] = useState(() => todayUtc())
  const [formError, setFormError] = useState<string | null>(null)
  const schema = buildSchema(today)
  type FormValues = z.infer<typeof schema>

  const billerItems = billers.map((biller) => ({ value: biller.code, label: `${biller.name} (${biller.code})` }))

  const {
    register,
    control,
    handleSubmit,
    formState: { errors, isSubmitting },
  } = useForm<FormValues>({
    resolver: zodResolver(schema),
    defaultValues: { billerCode: '', businessDate: yesterdayUtc(), file: undefined },
  })
  const chosenFile = useWatch({ control, name: 'file' }) as File | undefined

  async function onSubmit(values: FormValues) {
    setFormError(null)
    try {
      const report = await importSettlement.mutateAsync(values)
      toast.success(`Settlement imported: ${report.mismatchCount} differences`)
      onImported(report)
      onClose()
    } catch (error) {
      if (error instanceof ApiError && error.status === 409) {
        setFormError(
          'This biller and date were already reconciled. Open the existing report from the list.',
        )
        return
      }
      setFormError(errorMessage(error, 'Could not import the settlement file. Please try again.'))
    }
  }

  return (
    <form noValidate onSubmit={handleSubmit(onSubmit)} className="space-y-5">
      <DialogHeader>
        <DialogTitle>Import settlement</DialogTitle>
        <DialogDescription>
          Upload the biller&apos;s settlement CSV for one business date. PayLink compares it with its
          payments and records any differences for review.
        </DialogDescription>
      </DialogHeader>

      {formError && (
        <Alert variant="destructive">
          <AlertCircle aria-hidden="true" />
          <AlertDescription>{formError}</AlertDescription>
        </Alert>
      )}

      <FormField id="import-biller" label="Biller" error={errors.billerCode?.message}>
        <Controller
          control={control}
          name="billerCode"
          render={({ field }) => (
            <Select
              items={billerItems}
              value={field.value || null}
              onValueChange={(next) => {
                if (next) field.onChange(next)
              }}
            >
              <SelectTrigger
                id="import-biller"
                className="w-full"
                aria-invalid={Boolean(errors.billerCode)}
                aria-describedby={describedBy('import-biller', errors.billerCode?.message)}
              >
                <SelectValue placeholder="Choose a biller" />
              </SelectTrigger>
              <SelectContent alignItemWithTrigger={false} className="p-1.5">
                {billerItems.map((item) => (
                  <SelectItem key={item.value} value={item.value}>
                    {item.label}
                  </SelectItem>
                ))}
              </SelectContent>
            </Select>
          )}
        />
      </FormField>

      <FormField
        id="import-date"
        label="Business date"
        hint="The day the settlement covers. Cannot be in the future."
        error={errors.businessDate?.message}
      >
        <Input
          id="import-date"
          type="date"
          max={today}
          className="tabular-nums"
          aria-invalid={Boolean(errors.businessDate)}
          aria-describedby={describedBy('import-date', errors.businessDate?.message, 'hint')}
          {...register('businessDate')}
        />
      </FormField>

      <Controller
        control={control}
        name="file"
        render={({ field }) => (
          <div className="space-y-2">
            <span id="import-file-label" className="text-sm font-medium">
              Settlement file
            </span>
            <label
              htmlFor="import-file"
              className="flex cursor-pointer flex-col items-center justify-center gap-2 rounded-2xl border border-dashed border-border px-4 py-6 text-center transition-colors hover:bg-muted focus-within:ring-3 focus-within:ring-ring/50"
            >
              <span className="flex size-11 items-center justify-center rounded-full bg-muted">
                {chosenFile ? (
                  <FileText className="size-5" aria-hidden="true" />
                ) : (
                  <Upload className="size-5" aria-hidden="true" />
                )}
              </span>
              {chosenFile ? (
                <span className="space-y-0.5">
                  <span className="block max-w-full truncate font-medium">{chosenFile.name}</span>
                  <span className="block text-[13px] text-muted-foreground tabular-nums">
                    {formatBytes(chosenFile.size)}. Choose another file to replace it.
                  </span>
                </span>
              ) : (
                <span className="text-[13px] text-muted-foreground">
                  Choose a CSV file with a header row
                </span>
              )}
              <input
                id="import-file"
                type="file"
                accept=".csv,text/csv"
                className="sr-only"
                aria-labelledby="import-file-label"
                aria-invalid={Boolean(errors.file)}
                aria-describedby={describedBy('import-file', errors.file?.message)}
                onChange={(event) => field.onChange(event.target.files?.[0])}
                onBlur={field.onBlur}
              />
            </label>
            {errors.file?.message && (
              <p id="import-file-error" className="text-[13px] text-danger">
                {errors.file.message}
              </p>
            )}
          </div>
        )}
      />

      <DialogFooter>
        <Button type="button" variant="outline" onClick={onClose} disabled={isSubmitting}>
          Cancel
        </Button>
        <Button type="submit" disabled={isSubmitting}>
          {isSubmitting ? 'Importing...' : 'Import settlement'}
        </Button>
      </DialogFooter>
    </form>
  )
}
