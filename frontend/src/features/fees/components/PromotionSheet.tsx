import { useState } from 'react'
import { zodResolver } from '@hookform/resolvers/zod'
import { AlertCircle } from 'lucide-react'
import { Controller, useForm } from 'react-hook-form'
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
import { useSavePromotion } from '@/features/fees/api'
import { fromLocalInputValue, toLocalInputValue } from '@/features/fees/feeLabels'
import type { BillerResponse } from '@/shared/api/types/catalog'
import type { PromotionDto, PromotionRequest } from '@/shared/api/types/fees'

const formSchema = z
  .object({
    billerId: z.string().min(1, 'Choose a biller'),
    name: z.string().trim().min(2, 'At least 2 characters').max(120, 'At most 120 characters'),
    startsAt: z.string().min(1, 'Choose a start date and time'),
    endsAt: z.string().min(1, 'Choose an end date and time'),
    active: z.boolean(),
    reason: z.string().trim().max(200, 'At most 200 characters'),
  })
  .superRefine((values, ctx) => {
    if (values.startsAt && values.endsAt && new Date(values.endsAt) <= new Date(values.startsAt)) {
      ctx.addIssue({
        code: 'custom',
        path: ['endsAt'],
        message: 'The end must be after the start',
      })
    }
  })

type FormValues = z.infer<typeof formSchema>

function defaultValues(promotion: PromotionDto | null): FormValues {
  return {
    billerId: promotion?.billerId ?? '',
    name: promotion?.name ?? '',
    startsAt: promotion ? toLocalInputValue(promotion.startsAt) : '',
    endsAt: promotion ? toLocalInputValue(promotion.endsAt) : '',
    active: promotion?.active ?? true,
    reason: '',
  }
}

interface PromotionSheetProps {
  open: boolean
  onOpenChange: (open: boolean) => void
  /** null creates a promotion; otherwise the promotion to edit. */
  promotion: PromotionDto | null
  billers: BillerResponse[]
}

/** FR-24: zero-fee promotion windows per biller. */
export function PromotionSheet({ open, onOpenChange, promotion, billers }: PromotionSheetProps) {
  return (
    <Sheet open={open} onOpenChange={onOpenChange}>
      <SheetContent className="w-full overflow-y-auto data-[side=right]:w-full data-[side=right]:sm:max-w-xl">
        <SheetHeader>
          <SheetTitle className="text-[20px] font-semibold tracking-[-0.02em]">
            {promotion ? 'Edit promotion' : 'New promotion'}
          </SheetTitle>
          <SheetDescription>
            Services of the biller pay no PayLink fee while the window is open.
          </SheetDescription>
        </SheetHeader>
        {open && (
          <PromotionForm
            key={promotion?.id ?? 'new'}
            promotion={promotion}
            billers={billers}
            onSaved={() => onOpenChange(false)}
          />
        )}
      </SheetContent>
    </Sheet>
  )
}

function PromotionForm({
  promotion,
  billers,
  onSaved,
}: {
  promotion: PromotionDto | null
  billers: BillerResponse[]
  onSaved: () => void
}) {
  const savePromotion = useSavePromotion()
  const [formError, setFormError] = useState<string | null>(null)
  const catalogBillers = billers.map((biller) => ({ value: biller.id, label: biller.name }))
  const billerItems =
    promotion && !catalogBillers.some((item) => item.value === promotion.billerId)
      ? [...catalogBillers, { value: promotion.billerId, label: 'Disabled biller' }]
      : catalogBillers

  const {
    register,
    control,
    handleSubmit,
    formState: { errors, isSubmitting },
  } = useForm<FormValues>({
    resolver: zodResolver(formSchema),
    defaultValues: defaultValues(promotion),
  })

  async function onSubmit(values: FormValues) {
    setFormError(null)
    const payload: PromotionRequest = {
      billerId: values.billerId,
      name: values.name,
      startsAt: fromLocalInputValue(values.startsAt),
      endsAt: fromLocalInputValue(values.endsAt),
      active: values.active,
      ...(values.reason ? { reason: values.reason } : {}),
    }
    try {
      await savePromotion.mutateAsync({ id: promotion?.id, ...payload })
      toast.success('Promotion saved')
      onSaved()
    } catch (error) {
      setFormError(errorMessage(error, 'Could not save the promotion. Please try again.'))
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

      <FormField id="promo-biller" label="Biller" error={errors.billerId?.message}>
        <Controller
          control={control}
          name="billerId"
          render={({ field }) => (
            <Select
              items={billerItems}
              value={field.value || null}
              onValueChange={(next) => {
                if (next) field.onChange(next)
              }}
            >
              <SelectTrigger
                id="promo-biller"
                className="w-full"
                aria-invalid={Boolean(errors.billerId)}
                aria-describedby={describedBy('promo-biller', errors.billerId?.message)}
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

      <FormField id="promo-name" label="Name" error={errors.name?.message}>
        <Input
          id="promo-name"
          placeholder="December Electricity Zero Fee"
          aria-invalid={Boolean(errors.name)}
          aria-describedby={describedBy('promo-name', errors.name?.message)}
          {...register('name')}
        />
      </FormField>

      <div className="grid gap-4 sm:grid-cols-2">
        <FormField
          id="promo-starts"
          label="Starts"
          hint="Your local time. Stored in UTC."
          error={errors.startsAt?.message}
        >
          <Input
            id="promo-starts"
            type="datetime-local"
            className="tabular-nums"
            aria-invalid={Boolean(errors.startsAt)}
            aria-describedby={describedBy('promo-starts', errors.startsAt?.message, 'hint')}
            {...register('startsAt')}
          />
        </FormField>
        <FormField id="promo-ends" label="Ends" error={errors.endsAt?.message}>
          <Input
            id="promo-ends"
            type="datetime-local"
            className="tabular-nums"
            aria-invalid={Boolean(errors.endsAt)}
            aria-describedby={describedBy('promo-ends', errors.endsAt?.message)}
            {...register('endsAt')}
          />
        </FormField>
      </div>

      <div className="flex items-center gap-2.5">
        <input
          id="promo-active"
          type="checkbox"
          className="size-4 accent-primary"
          {...register('active')}
        />
        <Label htmlFor="promo-active" className="font-normal">
          Promotion is active
        </Label>
      </div>

      <FormField
        id="promo-reason"
        label="Reason (optional, recorded in audit log)"
        error={errors.reason?.message}
      >
        <Input
          id="promo-reason"
          placeholder="Holiday promotion approved"
          aria-invalid={Boolean(errors.reason)}
          aria-describedby={describedBy('promo-reason', errors.reason?.message)}
          {...register('reason')}
        />
      </FormField>

      <Button type="submit" disabled={isSubmitting} className="w-full sm:w-auto">
        {isSubmitting ? 'Saving...' : 'Save promotion'}
      </Button>
    </form>
  )
}
