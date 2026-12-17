import { type InputHTMLAttributes, useState } from 'react'
import { zodResolver } from '@hookform/resolvers/zod'
import { Banknote, CalendarDays, Gauge, AlertCircle } from 'lucide-react'
import { useForm, useWatch } from 'react-hook-form'
import { toast } from 'sonner'
import { z } from 'zod'
import { Alert, AlertDescription } from '@/components/ui/alert'
import { Button } from '@/components/ui/button'
import { Card, CardContent, CardDescription, CardHeader, CardTitle } from '@/components/ui/card'
import { Input } from '@/components/ui/input'
import { errorMessage } from '@/features/catalog/catalogLabels'
import { FormField } from '@/features/catalog/components/FormField'
import { useFraudLimits, useUpdateFraudLimits } from '@/features/fraud/api'
import type { FraudLimitsDto } from '@/shared/api/types/fraud'
import { ConfirmDialog } from '@/shared/components/ConfirmDialog'
import { ErrorState } from '@/shared/components/ErrorState'
import { LoadingState } from '@/shared/components/LoadingState'
import { PageHeader } from '@/shared/components/PageHeader'
import { formatMoney, moneySchema, parseMoney } from '@/shared/money'

const COUNT_PATTERN = /^\d{1,6}$/

const countSchema = (label: string) =>
  z
    .string()
    .trim()
    .regex(COUNT_PATTERN, `${label} must be a whole number`)
    .refine((value) => Number(value) >= 1, `${label} must be at least 1`)

const formSchema = z
  .object({
    singlePaymentMin: moneySchema(),
    singlePaymentMax: moneySchema(),
    dailyLimitBasic: moneySchema(),
    dailyLimitVerified: moneySchema(),
    velocityWindowSeconds: countSchema('Window'),
    velocityMaxPayments: countSchema('Max payments'),
    velocityBlockMinutes: countSchema('Block duration'),
  })
  .superRefine((values, ctx) => {
    if (
      moneyOk(values.singlePaymentMin) &&
      moneyOk(values.singlePaymentMax) &&
      parseMoney(values.singlePaymentMin).gte(parseMoney(values.singlePaymentMax))
    ) {
      ctx.addIssue({
        code: 'custom',
        path: ['singlePaymentMax'],
        message: 'Must be higher than the minimum',
      })
    }
    if (
      moneyOk(values.dailyLimitBasic) &&
      moneyOk(values.dailyLimitVerified) &&
      parseMoney(values.dailyLimitBasic).gt(parseMoney(values.dailyLimitVerified))
    ) {
      ctx.addIssue({
        code: 'custom',
        path: ['dailyLimitVerified'],
        message: 'Must be at least the basic limit',
      })
    }
  })

type FormValues = z.infer<typeof formSchema>

function moneyOk(value: string): boolean {
  return /^\d{1,9}(\.\d{1,2})?$/.test(value)
}

function toFormValues(limits: FraudLimitsDto): FormValues {
  return {
    singlePaymentMin: limits.singlePaymentMin,
    singlePaymentMax: limits.singlePaymentMax,
    dailyLimitBasic: limits.dailyLimitBasic,
    dailyLimitVerified: limits.dailyLimitVerified,
    velocityWindowSeconds: String(limits.velocityWindowSeconds),
    velocityMaxPayments: String(limits.velocityMaxPayments),
    velocityBlockMinutes: String(limits.velocityBlockMinutes),
  }
}

function toRequest(values: FormValues, reason: string): FraudLimitsDto & { reason: string } {
  return {
    singlePaymentMin: values.singlePaymentMin,
    singlePaymentMax: values.singlePaymentMax,
    dailyLimitBasic: values.dailyLimitBasic,
    dailyLimitVerified: values.dailyLimitVerified,
    velocityWindowSeconds: Number(values.velocityWindowSeconds),
    velocityMaxPayments: Number(values.velocityMaxPayments),
    velocityBlockMinutes: Number(values.velocityBlockMinutes),
    reason,
  }
}

/** Shows an amount for the summary sentences, or a dash while the input is not a valid amount. */
function money(value: string): string {
  return moneyOk(value) ? `EGP ${formatMoney(value)}` : 'EGP -'
}

/** FR-18, FR-19, FR-24: global fraud limits. Changes take effect on the next payment. */
export function AdminLimitsPage() {
  const limitsQuery = useFraudLimits()

  return (
    <div className="space-y-6">
      <PageHeader
        density="compact"
        title="Fraud limits"
        description="Global limits the fraud checks apply to every payment. Changes take effect on the next payment."
      />

      {limitsQuery.isError ? (
        <ErrorState error={limitsQuery.error} onRetry={() => void limitsQuery.refetch()} />
      ) : limitsQuery.isLoading || !limitsQuery.data ? (
        <LoadingState variant="cards" count={3} />
      ) : (
        <LimitsForm limits={limitsQuery.data} />
      )}
    </div>
  )
}

function LimitsForm({ limits }: { limits: FraudLimitsDto }) {
  const updateLimits = useUpdateFraudLimits()
  const [formError, setFormError] = useState<string | null>(null)
  const [confirmOpen, setConfirmOpen] = useState(false)
  const [pendingValues, setPendingValues] = useState<FormValues | null>(null)

  const defaults = toFormValues(limits)
  const {
    register,
    control,
    handleSubmit,
    reset,
    formState: { errors, isDirty },
  } = useForm<FormValues>({
    resolver: zodResolver(formSchema),
    defaultValues: defaults,
  })
  const values = useWatch({ control }) as FormValues

  function requestSave(valid: FormValues) {
    setFormError(null)
    setPendingValues(valid)
    setConfirmOpen(true)
  }

  async function confirmSave(reason?: string) {
    if (!pendingValues || !reason) return
    try {
      const saved = await updateLimits.mutateAsync(toRequest(pendingValues, reason))
      toast.success('Fraud limits updated')
      setConfirmOpen(false)
      setPendingValues(null)
      reset(toFormValues(saved))
    } catch (error) {
      setConfirmOpen(false)
      setFormError(errorMessage(error, 'Could not update the limits. Please try again.'))
    }
  }

  return (
    <form noValidate onSubmit={handleSubmit(requestSave)} className="space-y-6">
      {formError && (
        <Alert variant="destructive">
          <AlertCircle aria-hidden="true" />
          <AlertDescription>{formError}</AlertDescription>
        </Alert>
      )}

      <div className="grid gap-4 lg:grid-cols-3">
        <Card>
          <CardHeader className="flex flex-row items-center justify-between pb-2">
            <CardTitle>Single payment</CardTitle>
            <Banknote className="size-4 text-muted-foreground" aria-hidden="true" />
          </CardHeader>
          <CardContent className="space-y-4">
            <FormField id="limit-single-min" label="Minimum" error={errors.singlePaymentMin?.message}>
              <EgpInput
                id="limit-single-min"
                error={errors.singlePaymentMin?.message}
                {...register('singlePaymentMin')}
              />
            </FormField>
            <FormField id="limit-single-max" label="Maximum" error={errors.singlePaymentMax?.message}>
              <EgpInput
                id="limit-single-max"
                error={errors.singlePaymentMax?.message}
                {...register('singlePaymentMax')}
              />
            </FormField>
          </CardContent>
        </Card>

        <Card>
          <CardHeader className="flex flex-row items-center justify-between pb-2">
            <CardTitle>Daily limits</CardTitle>
            <CalendarDays className="size-4 text-muted-foreground" aria-hidden="true" />
          </CardHeader>
          <CardContent className="space-y-4">
            <FormField id="limit-daily-basic" label="Basic customers" error={errors.dailyLimitBasic?.message}>
              <EgpInput
                id="limit-daily-basic"
                error={errors.dailyLimitBasic?.message}
                {...register('dailyLimitBasic')}
              />
            </FormField>
            <FormField
              id="limit-daily-verified"
              label="Verified customers"
              error={errors.dailyLimitVerified?.message}
            >
              <EgpInput
                id="limit-daily-verified"
                error={errors.dailyLimitVerified?.message}
                {...register('dailyLimitVerified')}
              />
            </FormField>
          </CardContent>
        </Card>

        <Card>
          <CardHeader className="flex flex-row items-center justify-between pb-2">
            <CardTitle>Velocity</CardTitle>
            <Gauge className="size-4 text-muted-foreground" aria-hidden="true" />
          </CardHeader>
          <CardContent className="space-y-4">
            <FormField
              id="limit-window"
              label="Window (seconds)"
              error={errors.velocityWindowSeconds?.message}
            >
              <CountInput
                id="limit-window"
                error={errors.velocityWindowSeconds?.message}
                {...register('velocityWindowSeconds')}
              />
            </FormField>
            <FormField
              id="limit-max-payments"
              label="Max payments in window"
              error={errors.velocityMaxPayments?.message}
            >
              <CountInput
                id="limit-max-payments"
                error={errors.velocityMaxPayments?.message}
                {...register('velocityMaxPayments')}
              />
            </FormField>
            <FormField
              id="limit-block"
              label="Block duration (minutes)"
              error={errors.velocityBlockMinutes?.message}
            >
              <CountInput
                id="limit-block"
                error={errors.velocityBlockMinutes?.message}
                {...register('velocityBlockMinutes')}
              />
            </FormField>
          </CardContent>
        </Card>
      </div>

      <Card className="bg-muted shadow-none ring-0">
        <CardHeader>
          <CardTitle className="text-[15px]">In plain words</CardTitle>
          <CardDescription>Rebuilt from the values above. Nothing is saved yet.</CardDescription>
        </CardHeader>
        <CardContent className="space-y-1.5 text-[15px] tabular-nums">
          <p>
            Payments must be between {money(values.singlePaymentMin ?? '')} and{' '}
            {money(values.singlePaymentMax ?? '')}.
          </p>
          <p>
            Basic customers can pay up to {money(values.dailyLimitBasic ?? '')} a day, verified
            customers {money(values.dailyLimitVerified ?? '')}.
          </p>
          <p>
            More than {values.velocityMaxPayments || '-'} payments in{' '}
            {values.velocityWindowSeconds || '-'} seconds blocks the customer for{' '}
            {values.velocityBlockMinutes || '-'} minutes.
          </p>
        </CardContent>
      </Card>

      <div className="flex flex-col-reverse gap-2 sm:flex-row sm:justify-end">
        <Button
          type="button"
          variant="ghost"
          disabled={!isDirty || updateLimits.isPending}
          onClick={() => {
            reset(defaults)
            setFormError(null)
          }}
        >
          Discard changes
        </Button>
        <Button type="submit" disabled={!isDirty || updateLimits.isPending}>
          Save changes
        </Button>
      </div>

      <ConfirmDialog
        open={confirmOpen}
        onOpenChange={(open) => {
          if (!open) {
            setConfirmOpen(false)
            setPendingValues(null)
          }
        }}
        title="Update fraud limits?"
        description="New limits apply to the next payment and are recorded in the audit log."
        confirmLabel="Update limits"
        requireReason
        isPending={updateLimits.isPending}
        onConfirm={confirmSave}
      />
    </form>
  )
}

interface FieldInputProps extends InputHTMLAttributes<HTMLInputElement> {
  id: string
  error?: string
}

/** Money input with an absolute "EGP" prefix inside the field. */
function EgpInput({ id, error, ...props }: FieldInputProps) {
  return (
    <div className="relative">
      <span
        className="pointer-events-none absolute top-1/2 left-3 -translate-y-1/2 text-[13px] font-medium text-muted-foreground"
        aria-hidden="true"
      >
        EGP
      </span>
      <Input
        id={id}
        inputMode="decimal"
        className="pl-12 tabular-nums"
        aria-invalid={Boolean(error)}
        aria-describedby={error ? `${id}-error` : undefined}
        {...props}
      />
    </div>
  )
}

function CountInput({ id, error, ...props }: FieldInputProps) {
  return (
    <Input
      id={id}
      inputMode="numeric"
      className="tabular-nums"
      aria-invalid={Boolean(error)}
      aria-describedby={error ? `${id}-error` : undefined}
      {...props}
    />
  )
}
