import { useState } from 'react'
import { zodResolver } from '@hookform/resolvers/zod'
import Decimal from 'decimal.js'
import { AlertCircle, Plus, Trash2 } from 'lucide-react'
import { Controller, useFieldArray, useForm, useWatch } from 'react-hook-form'
import { toast } from 'sonner'
import { z } from 'zod'
import { Alert, AlertDescription } from '@/components/ui/alert'
import { Button } from '@/components/ui/button'
import { Input } from '@/components/ui/input'
import { Label } from '@/components/ui/label'
import {
  Select,
  SelectContent,
  SelectItem,
  SelectTrigger,
  SelectValue,
} from '@/components/ui/select'
import {
  Sheet,
  SheetContent,
  SheetDescription,
  SheetHeader,
  SheetTitle,
} from '@/components/ui/sheet'
import { describedBy, errorMessage } from '@/features/catalog/catalogLabels'
import { FormField } from '@/features/catalog/components/FormField'
import { useSaveFeeRule } from '@/features/fees/api'
import {
  fractionToPercent,
  MONEY_PATTERN,
  percentageFee,
  percentToFraction,
  RULE_TYPE_LABELS,
  RULE_TYPES,
  tieredFee,
} from '@/features/fees/feeLabels'
import { ApiError } from '@/shared/api/client'
import type { BillerResponse } from '@/shared/api/types/catalog'
import type { FeeRuleDto, FeeRuleRequest, FeeRuleType, FeeTierDto } from '@/shared/api/types/fees'
import { Money } from '@/shared/components/Money'
import { parseMoney } from '@/shared/money'

const PERCENT_PATTERN = /^\d{1,3}(\.\d{1,2})?$/

const formSchema = z
  .object({
    serviceId: z.string().min(1, 'Choose a service'),
    type: z.enum(RULE_TYPES as [FeeRuleType, ...FeeRuleType[]]),
    fixedAmount: z.string().trim(),
    percent: z.string().trim(),
    minFee: z.string().trim(),
    tiers: z.array(z.object({ upTo: z.string().trim(), fee: z.string().trim() })),
    active: z.boolean(),
    reason: z.string().trim().max(200, 'At most 200 characters'),
  })
  .superRefine((values, ctx) => {
    if (values.type === 'FIXED' && !MONEY_PATTERN.test(values.fixedAmount)) {
      ctx.addIssue({
        code: 'custom',
        path: ['fixedAmount'],
        message: 'Enter an amount with up to 2 decimal places',
      })
    }
    if (values.type === 'PERCENTAGE') {
      if (!PERCENT_PATTERN.test(values.percent) || parseMoney(values.percent).gt(100)) {
        ctx.addIssue({
          code: 'custom',
          path: ['percent'],
          message: 'Enter a rate from 0 to 100, with up to 2 decimal places',
        })
      }
      if (!MONEY_PATTERN.test(values.minFee)) {
        ctx.addIssue({
          code: 'custom',
          path: ['minFee'],
          message: 'Enter an amount with up to 2 decimal places',
        })
      }
    }
    if (values.type === 'TIERED') {
      const last = values.tiers.length - 1
      values.tiers.forEach((tier, index) => {
        if (!MONEY_PATTERN.test(tier.fee)) {
          ctx.addIssue({ code: 'custom', path: ['tiers', index, 'fee'], message: 'Enter a fee' })
        }
        // The last bracket is open-ended ("and above") and its upper bound is ignored.
        if (index === last) return
        if (!MONEY_PATTERN.test(tier.upTo)) {
          ctx.addIssue({
            code: 'custom',
            path: ['tiers', index, 'upTo'],
            message: 'Enter an upper bound',
          })
          return
        }
        const previous = values.tiers[index - 1]?.upTo
        if (
          index > 0 &&
          previous &&
          MONEY_PATTERN.test(previous) &&
          parseMoney(tier.upTo).lte(parseMoney(previous))
        ) {
          ctx.addIssue({
            code: 'custom',
            path: ['tiers', index, 'upTo'],
            message: 'Must be higher than the bracket above',
          })
        }
      })
    }
  })

type FormValues = z.infer<typeof formSchema>

const EMPTY_TIER = { upTo: '', fee: '' }

function defaultValues(rule: FeeRuleDto | null): FormValues {
  if (!rule) {
    return {
      serviceId: '',
      type: 'FIXED',
      fixedAmount: '',
      percent: '',
      minFee: '',
      tiers: [{ ...EMPTY_TIER }, { ...EMPTY_TIER }],
      active: true,
      reason: '',
    }
  }
  const sorted = [...(rule.tiers ?? [])].sort((a, b) => {
    if (a.upTo === null) return 1
    if (b.upTo === null) return -1
    return parseMoney(a.upTo).comparedTo(parseMoney(b.upTo))
  })
  return {
    serviceId: rule.serviceId,
    type: rule.type,
    fixedAmount: rule.fixedAmount ?? '',
    percent: rule.percentageRate ? fractionToPercent(rule.percentageRate) : '',
    minFee: rule.minFee ?? '',
    tiers:
      sorted.length > 0
        ? sorted.map((tier: FeeTierDto) => ({ upTo: tier.upTo ?? '', fee: tier.fee }))
        : [{ ...EMPTY_TIER }],
    active: rule.active,
    reason: '',
  }
}

/** Builds the request body. The last bracket is always the open-ended one, sent with upTo null. */
function toRequest(values: FormValues, serviceId: string): FeeRuleRequest {
  const base = {
    serviceId,
    type: values.type,
    active: values.active,
    ...(values.reason ? { reason: values.reason } : {}),
  }
  if (values.type === 'FIXED') {
    return { ...base, fixedAmount: values.fixedAmount, percentageRate: null, minFee: null, tiers: null }
  }
  if (values.type === 'PERCENTAGE') {
    return {
      ...base,
      fixedAmount: null,
      percentageRate: percentToFraction(values.percent),
      minFee: values.minFee,
      tiers: null,
    }
  }
  const last = values.tiers.length - 1
  return {
    ...base,
    fixedAmount: null,
    percentageRate: null,
    minFee: null,
    tiers: values.tiers.map((tier, index) => ({
      upTo: index === last ? null : tier.upTo,
      fee: tier.fee,
    })),
  }
}

/** Live preview with the same arithmetic as the backend strategies. Null when the input is not usable yet. */
function previewFee(values: FormValues, sample: string): string | null {
  if (!MONEY_PATTERN.test(sample)) return null
  if (values.type === 'FIXED') {
    return MONEY_PATTERN.test(values.fixedAmount) ? parseMoney(values.fixedAmount).toFixed(2) : null
  }
  if (values.type === 'PERCENTAGE') {
    if (!PERCENT_PATTERN.test(values.percent)) return null
    return percentageFee(sample, percentToFraction(values.percent), values.minFee)
  }
  const tiers: FeeTierDto[] = values.tiers.map((tier, index) => ({
    upTo: index === values.tiers.length - 1 ? null : tier.upTo,
    fee: tier.fee,
  }))
  if (!tiers.every((tier) => MONEY_PATTERN.test(tier.fee))) return null
  return tieredFee(sample, tiers)
}

interface FeeRuleSheetProps {
  open: boolean
  onOpenChange: (open: boolean) => void
  /** null creates a rule; otherwise the rule to edit. */
  rule: FeeRuleDto | null
  billers: BillerResponse[]
}

/** FR-16 / FR-24: create or edit the fee rule of one service. */
export function FeeRuleSheet({ open, onOpenChange, rule, billers }: FeeRuleSheetProps) {
  return (
    <Sheet open={open} onOpenChange={onOpenChange}>
      <SheetContent className="w-full overflow-y-auto data-[side=right]:w-full data-[side=right]:sm:max-w-xl">
        <SheetHeader>
          <SheetTitle className="text-[20px] font-semibold tracking-[-0.02em]">
            {rule ? 'Edit fee rule' : 'New fee rule'}
          </SheetTitle>
          <SheetDescription>
            One rule per service. Changes apply to the next quote straight away.
          </SheetDescription>
        </SheetHeader>
        {open && (
          <FeeRuleForm
            key={rule?.id ?? 'new'}
            rule={rule}
            billers={billers}
            onSaved={() => onOpenChange(false)}
          />
        )}
      </SheetContent>
    </Sheet>
  )
}

function FeeRuleForm({
  rule,
  billers,
  onSaved,
}: {
  rule: FeeRuleDto | null
  billers: BillerResponse[]
  onSaved: () => void
}) {
  const saveRule = useSaveFeeRule()
  const [formError, setFormError] = useState<string | null>(null)
  const [sampleAmount, setSampleAmount] = useState('250.00')

  const catalogItems = billers.flatMap((biller) =>
    biller.services.map((service) => ({
      value: service.id,
      label: `${biller.name} · ${service.name}`,
    })),
  )
  const serviceItems =
    rule && !catalogItems.some((item) => item.value === rule.serviceId)
      ? [...catalogItems, { value: rule.serviceId, label: `${rule.serviceCode} (disabled service)` }]
      : catalogItems

  const {
    register,
    control,
    handleSubmit,
    setError,
    formState: { errors, isSubmitting },
  } = useForm<FormValues>({
    resolver: zodResolver(formSchema),
    defaultValues: defaultValues(rule),
  })
  const { fields, append, insert, remove } = useFieldArray({ control, name: 'tiers' })
  const values = useWatch({ control }) as FormValues
  const fee = previewFee(values, sampleAmount)
  const lastTierIndex = fields.length - 1

  async function onSubmit(form: FormValues) {
    setFormError(null)
    const serviceId = rule ? rule.serviceId : form.serviceId
    try {
      await saveRule.mutateAsync({ id: rule?.id, ...toRequest(form, serviceId) })
      toast.success('Fee rule saved')
      onSaved()
    } catch (error) {
      if (error instanceof ApiError && error.code === 'FEE_RULE_ALREADY_EXISTS') {
        setError(
          'serviceId',
          { message: 'This service already has a fee rule. Edit that rule instead.' },
          { shouldFocus: true },
        )
        return
      }
      setFormError(errorMessage(error, 'Could not save the fee rule. Please try again.'))
    }
  }

  return (
    <form noValidate onSubmit={handleSubmit(onSubmit)} className="space-y-5 px-4 pb-6">
      {formError && (
        <Alert variant="destructive">
          <AlertCircle aria-hidden="true" />
          <AlertDescription>{formError}</AlertDescription>
        </Alert>
      )}

      <FormField
        id="fee-service"
        label="Service"
        hint={rule ? 'A rule belongs to one service. Create a new rule to change it.' : undefined}
        error={errors.serviceId?.message}
      >
        <Controller
          control={control}
          name="serviceId"
          render={({ field }) => (
            <Select
              items={serviceItems}
              value={field.value || null}
              disabled={rule !== null}
              onValueChange={(next) => {
                if (next) field.onChange(next)
              }}
            >
              <SelectTrigger
                id="fee-service"
                className="w-full"
                aria-invalid={Boolean(errors.serviceId)}
                aria-describedby={describedBy('fee-service', errors.serviceId?.message, 'hint')}
              >
                <SelectValue placeholder="Choose a biller and service" />
              </SelectTrigger>
              <SelectContent alignItemWithTrigger={false} className="p-1.5">
                {serviceItems.map((item) => (
                  <SelectItem key={item.value} value={item.value}>
                    {item.label}
                  </SelectItem>
                ))}
              </SelectContent>
            </Select>
          )}
        />
      </FormField>

      <div className="space-y-2">
        <p id="fee-strategy-label" className="text-sm font-medium">
          Strategy
        </p>
        <Controller
          control={control}
          name="type"
          render={({ field }) => (
            <div
              role="radiogroup"
              aria-labelledby="fee-strategy-label"
              className="grid grid-cols-1 gap-2 sm:grid-cols-3"
            >
              {RULE_TYPES.map((option) => {
                const selected = field.value === option
                return (
                  <Button
                    key={option}
                    type="button"
                    role="radio"
                    aria-checked={selected}
                    variant={selected ? 'default' : 'outline'}
                    onClick={() => field.onChange(option)}
                    className="w-full"
                  >
                    {RULE_TYPE_LABELS[option]}
                  </Button>
                )
              })}
            </div>
          )}
        />
      </div>

      {values.type === 'FIXED' && (
        <FormField id="fee-fixed" label="Fixed fee (EGP)" error={errors.fixedAmount?.message}>
          <Input
            id="fee-fixed"
            inputMode="decimal"
            placeholder="2.50"
            className="tabular-nums"
            aria-invalid={Boolean(errors.fixedAmount)}
            aria-describedby={describedBy('fee-fixed', errors.fixedAmount?.message)}
            {...register('fixedAmount')}
          />
        </FormField>
      )}

      {values.type === 'PERCENTAGE' && (
        <div className="grid gap-4 sm:grid-cols-2">
          <FormField id="fee-percent" label="Rate (%)" error={errors.percent?.message}>
            <Input
              id="fee-percent"
              inputMode="decimal"
              placeholder="1.5"
              className="tabular-nums"
              aria-invalid={Boolean(errors.percent)}
              aria-describedby={describedBy('fee-percent', errors.percent?.message)}
              {...register('percent')}
            />
          </FormField>
          <FormField id="fee-min" label="Minimum fee (EGP)" error={errors.minFee?.message}>
            <Input
              id="fee-min"
              inputMode="decimal"
              placeholder="1.00"
              className="tabular-nums"
              aria-invalid={Boolean(errors.minFee)}
              aria-describedby={describedBy('fee-min', errors.minFee?.message)}
              {...register('minFee')}
            />
          </FormField>
        </div>
      )}

      {values.type === 'TIERED' && (
        <section aria-labelledby="fee-tiers-title" className="space-y-3">
          <div className="flex items-center justify-between gap-3">
            <h3 id="fee-tiers-title" className="text-sm font-medium">
              Brackets
            </h3>
            <Button
              type="button"
              variant="ghost"
              size="sm"
              onClick={() => insert(lastTierIndex, { ...EMPTY_TIER })}
            >
              <Plus className="size-4" aria-hidden="true" />
              Add tier
            </Button>
          </div>
          <p className="text-[13px] text-muted-foreground">
            A bill up to each bound pays that bracket&apos;s fee. The last bracket applies to every
            larger bill.
          </p>
          <div className="grid grid-cols-[1fr_1fr_auto] gap-2 text-[13px] font-medium text-muted-foreground">
            <span>Up to (EGP)</span>
            <span>Fee (EGP)</span>
            <span className="sr-only">Remove</span>
          </div>
          <ul className="space-y-2">
            {fields.map((item, index) => {
              const isLast = index === lastTierIndex
              const upToError = errors.tiers?.[index]?.upTo?.message
              const feeError = errors.tiers?.[index]?.fee?.message
              return (
                <li key={item.id} className="grid grid-cols-[1fr_1fr_auto] items-start gap-2">
                  <div className="space-y-1">
                    {isLast ? (
                      <Input
                        disabled
                        value=""
                        placeholder="and above"
                        aria-label={`Bracket ${index + 1} upper bound (and above)`}
                        className="tabular-nums"
                      />
                    ) : (
                      <Input
                        inputMode="decimal"
                        placeholder="200.00"
                        className="tabular-nums"
                        aria-label={`Bracket ${index + 1} up to (EGP)`}
                        aria-invalid={Boolean(upToError)}
                        {...register(`tiers.${index}.upTo`)}
                      />
                    )}
                    {upToError && <p className="text-[13px] text-danger">{upToError}</p>}
                  </div>
                  <div className="space-y-1">
                    <Input
                      inputMode="decimal"
                      placeholder="2.00"
                      className="tabular-nums"
                      aria-label={`Bracket ${index + 1} fee (EGP)`}
                      aria-invalid={Boolean(feeError)}
                      {...register(`tiers.${index}.fee`)}
                    />
                    {feeError && <p className="text-[13px] text-danger">{feeError}</p>}
                  </div>
                  <Button
                    type="button"
                    variant="ghost"
                    size="icon-sm"
                    disabled={fields.length === 1}
                    onClick={() => remove(index)}
                    aria-label={`Remove bracket ${index + 1}`}
                  >
                    <Trash2 className="size-4" aria-hidden="true" />
                  </Button>
                </li>
              )
            })}
          </ul>
          {fields.length === 0 && (
            <Button type="button" variant="outline" size="sm" onClick={() => append({ ...EMPTY_TIER })}>
              <Plus className="size-4" aria-hidden="true" />
              Add the first bracket
            </Button>
          )}
        </section>
      )}

      <div className="space-y-3 rounded-2xl bg-muted px-4 py-4">
        <FormField id="fee-sample" label="Preview on a bill of (EGP)">
          <Input
            id="fee-sample"
            inputMode="decimal"
            value={sampleAmount}
            onChange={(event) => setSampleAmount(event.target.value)}
            className="w-40 bg-card tabular-nums"
          />
        </FormField>
        <p className="text-[15px]" aria-live="polite">
          {fee !== null ? (
            <>
              On a {new Decimal(sampleAmount).toFixed(2)} EGP bill the fee is{' '}
              <Money value={fee} size="sm" />
            </>
          ) : (
            <span className="text-muted-foreground">Enter valid values to see the fee.</span>
          )}
        </p>
      </div>

      <div className="flex items-center gap-2.5">
        <input
          id="fee-active"
          type="checkbox"
          className="size-4 accent-primary"
          {...register('active')}
        />
        <Label htmlFor="fee-active" className="font-normal">
          Rule is active
        </Label>
      </div>

      <FormField
        id="fee-reason"
        label="Reason (optional, recorded in audit log)"
        error={errors.reason?.message}
      >
        <Input
          id="fee-reason"
          placeholder="Q1 fee review"
          aria-invalid={Boolean(errors.reason)}
          aria-describedby={describedBy('fee-reason', errors.reason?.message)}
          {...register('reason')}
        />
      </FormField>

      <Button type="submit" disabled={isSubmitting} className="w-full sm:w-auto">
        {isSubmitting ? 'Saving...' : 'Save fee rule'}
      </Button>
    </form>
  )
}
