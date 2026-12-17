import { useState } from 'react'
import { zodResolver } from '@hookform/resolvers/zod'
import { AlertCircle, Plus, Trash2 } from 'lucide-react'
import { useFieldArray, useForm, type FieldPath } from 'react-hook-form'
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
import { Label } from '@/components/ui/label'
import { useCreateService, useUpdateService } from '@/features/catalog/api'
import {
  describedBy,
  FIELD_NAME_PATTERN,
  SERVICE_CODE_PATTERN,
  toFormPath,
} from '@/features/catalog/catalogLabels'
import { FormField } from '@/features/catalog/components/FormField'
import { ApiError } from '@/shared/api/client'
import type { AdminServiceDto } from '@/shared/api/types/catalog'
import { moneySchema, parseMoney } from '@/shared/money'

function compiles(pattern: string): boolean {
  try {
    new RegExp(pattern)
    return true
  } catch {
    return false
  }
}

const inputFieldSchema = z.object({
  name: z
    .string()
    .trim()
    .regex(FIELD_NAME_PATTERN, 'Use snake_case: a lowercase letter, then letters, digits or _'),
  label: z.string().trim().min(1, 'Enter a label').max(100, 'At most 100 characters'),
  pattern: z
    .string()
    .trim()
    .max(200, 'At most 200 characters')
    .refine((value) => value === '' || compiles(value), 'This is not a valid regular expression'),
  required: z.boolean(),
})

const serviceSchema = z
  .object({
    code: z
      .string()
      .trim()
      .regex(SERVICE_CODE_PATTERN, '3 to 30 characters: uppercase letters, digits or _, starting with a letter'),
    name: z.string().trim().min(2, 'At least 2 characters').max(80, 'At most 80 characters'),
    minAmount: moneySchema().refine((value) => parseMoney(value).gt(0), 'Must be more than 0.00'),
    maxAmount: moneySchema(),
    inputFields: z.array(inputFieldSchema).min(1, 'Add at least one input field'),
    reason: z.string().trim().min(3, 'At least 3 characters').max(200, 'At most 200 characters'),
  })
  .superRefine((values, ctx) => {
    const amounts = [values.minAmount, values.maxAmount]
    if (amounts.every((value) => /^\d{1,9}(\.\d{1,2})?$/.test(value.trim()))) {
      if (parseMoney(values.maxAmount).lt(parseMoney(values.minAmount))) {
        ctx.addIssue({ code: 'custom', path: ['maxAmount'], message: 'Must be at least the minimum' })
      }
    }
    const seen = new Set<string>()
    values.inputFields.forEach((field, index) => {
      const name = field.name.trim()
      if (name && seen.has(name)) {
        ctx.addIssue({ code: 'custom', path: ['inputFields', index, 'name'], message: 'Names must be unique' })
      }
      seen.add(name)
    })
  })

type ServiceFormValues = z.infer<typeof serviceSchema>

const EMPTY_FIELD = { name: '', label: '', pattern: '', required: true }

interface ServiceFormDialogProps {
  open: boolean
  onOpenChange: (open: boolean) => void
  billerId: string
  billerName: string
  /** null adds a new service; otherwise the service to edit. */
  service: AdminServiceDto | null
}

/** FR-6: add or edit one service of a biller, with its amount range and required input fields. */
export function ServiceFormDialog(props: ServiceFormDialogProps) {
  return (
    <Dialog open={props.open} onOpenChange={props.onOpenChange}>
      <DialogContent className="max-h-[90vh] overflow-y-auto sm:max-w-2xl">
        {/* Mounted only while open, so every opening starts from the service's saved values. */}
        {props.open && <ServiceForm {...props} />}
      </DialogContent>
    </Dialog>
  )
}

function ServiceForm({ onOpenChange, billerId, billerName, service }: ServiceFormDialogProps) {
  const createService = useCreateService()
  const updateService = useUpdateService()
  const [formError, setFormError] = useState<string | null>(null)
  const isEdit = service !== null

  const {
    register,
    control,
    handleSubmit,
    setError,
    formState: { errors, isSubmitting },
  } = useForm<ServiceFormValues>({
    resolver: zodResolver(serviceSchema),
    defaultValues: {
      code: service?.code ?? '',
      name: service?.name ?? '',
      minAmount: service?.minAmount ?? '',
      maxAmount: service?.maxAmount ?? '',
      inputFields: service?.inputFields.map((field) => ({ ...field, pattern: field.pattern ?? '' })) ?? [
        EMPTY_FIELD,
      ],
      reason: '',
    },
  })
  const { fields, append, remove } = useFieldArray({ control, name: 'inputFields' })

  async function onSubmit(values: ServiceFormValues) {
    setFormError(null)
    const inputFields = values.inputFields.map((field) => ({
      ...field,
      pattern: field.pattern === '' ? null : field.pattern,
    }))
    try {
      if (service) {
        await updateService.mutateAsync({
          billerId,
          serviceId: service.id,
          name: values.name,
          minAmount: values.minAmount,
          maxAmount: values.maxAmount,
          inputFields,
          reason: values.reason,
        })
        toast.success(`${values.name} updated`)
      } else {
        await createService.mutateAsync({ billerId, ...values, inputFields })
        toast.success(`${values.name} added to ${billerName}`)
      }
      onOpenChange(false)
    } catch (error) {
      if (!(error instanceof ApiError)) {
        setFormError('Could not save the service. Please try again.')
        return
      }
      if (error.code === 'DUPLICATE_SERVICE_CODE') {
        setError('code', { message: `${billerName} already has a service with this code` }, { shouldFocus: true })
        return
      }
      if (error.errors && error.errors.length > 0) {
        error.errors.forEach((fieldError, index) =>
          setError(toFormPath(fieldError.field) as FieldPath<ServiceFormValues>, { message: fieldError.message }, {
            shouldFocus: index === 0,
          }),
        )
        return
      }
      setFormError(error.message)
    }
  }

  return (
    <>
      <DialogHeader>
        <DialogTitle>{isEdit ? `Edit ${service.name}` : `Add a service to ${billerName}`}</DialogTitle>
        <DialogDescription>
          Customers see the input fields below when they pay this service. Changes are recorded in
          the audit log.
        </DialogDescription>
      </DialogHeader>

      <form id="service-form" noValidate onSubmit={handleSubmit(onSubmit)} className="space-y-5">
        {formError && (
          <Alert variant="destructive">
            <AlertCircle aria-hidden="true" />
            <AlertDescription>{formError}</AlertDescription>
          </Alert>
        )}

        <div className="grid gap-4 sm:grid-cols-2">
          <FormField
            id="service-code"
            label="Service code"
            hint={isEdit ? 'Codes cannot be changed.' : 'For example GAS_BILL. Cannot be changed later.'}
            error={errors.code?.message}
          >
            <Input
              id="service-code"
              className="font-mono uppercase"
              disabled={isEdit}
              aria-invalid={Boolean(errors.code)}
              aria-describedby={describedBy('service-code', errors.code?.message, 'hint')}
              {...register('code', { setValueAs: (value: string) => value.toUpperCase() })}
            />
          </FormField>
          <FormField id="service-name" label="Name" error={errors.name?.message}>
            <Input
              id="service-name"
              aria-invalid={Boolean(errors.name)}
              aria-describedby={describedBy('service-name', errors.name?.message)}
              {...register('name')}
            />
          </FormField>
          <FormField id="service-min" label="Minimum amount (EGP)" error={errors.minAmount?.message}>
            <Input
              id="service-min"
              inputMode="decimal"
              placeholder="5.00"
              aria-invalid={Boolean(errors.minAmount)}
              aria-describedby={describedBy('service-min', errors.minAmount?.message)}
              {...register('minAmount')}
            />
          </FormField>
          <FormField id="service-max" label="Maximum amount (EGP)" error={errors.maxAmount?.message}>
            <Input
              id="service-max"
              inputMode="decimal"
              placeholder="10000.00"
              aria-invalid={Boolean(errors.maxAmount)}
              aria-describedby={describedBy('service-max', errors.maxAmount?.message)}
              {...register('maxAmount')}
            />
          </FormField>
        </div>

        <fieldset className="space-y-3">
          <legend className="text-[15px] font-semibold">Input fields</legend>
          {errors.inputFields?.root?.message || errors.inputFields?.message ? (
            <p className="text-[13px] text-danger">
              {errors.inputFields?.root?.message ?? errors.inputFields?.message}
            </p>
          ) : null}
          {fields.map((field, index) => {
            const fieldErrors = errors.inputFields?.[index]
            const prefix = `input-field-${index}`
            return (
              <div key={field.id} className="grid gap-3 rounded-2xl border border-border/60 p-4 sm:grid-cols-2">
                <FormField id={`${prefix}-name`} label="Field name" error={fieldErrors?.name?.message}>
                  <Input
                    id={`${prefix}-name`}
                    className="font-mono"
                    placeholder="account_number"
                    aria-invalid={Boolean(fieldErrors?.name)}
                    aria-describedby={describedBy(`${prefix}-name`, fieldErrors?.name?.message)}
                    {...register(`inputFields.${index}.name`)}
                  />
                </FormField>
                <FormField id={`${prefix}-label`} label="Label" error={fieldErrors?.label?.message}>
                  <Input
                    id={`${prefix}-label`}
                    placeholder="Account Number"
                    aria-invalid={Boolean(fieldErrors?.label)}
                    aria-describedby={describedBy(`${prefix}-label`, fieldErrors?.label?.message)}
                    {...register(`inputFields.${index}.label`)}
                  />
                </FormField>
                <FormField
                  id={`${prefix}-pattern`}
                  label="Pattern (optional regular expression)"
                  error={fieldErrors?.pattern?.message}
                >
                  <Input
                    id={`${prefix}-pattern`}
                    className="font-mono"
                    placeholder="^[0-9]{9}$"
                    aria-invalid={Boolean(fieldErrors?.pattern)}
                    aria-describedby={describedBy(`${prefix}-pattern`, fieldErrors?.pattern?.message)}
                    {...register(`inputFields.${index}.pattern`)}
                  />
                </FormField>
                <div className="flex items-end justify-between gap-3">
                  <Label htmlFor={`${prefix}-required`} className="min-h-11 items-center">
                    <input
                      id={`${prefix}-required`}
                      type="checkbox"
                      className="size-4 accent-primary"
                      {...register(`inputFields.${index}.required`)}
                    />
                    Required
                  </Label>
                  <Button
                    type="button"
                    variant="ghost"
                    size="icon-sm"
                    onClick={() => remove(index)}
                    disabled={fields.length === 1}
                    aria-label={`Remove input field ${index + 1}`}
                  >
                    <Trash2 className="size-4" aria-hidden="true" />
                  </Button>
                </div>
              </div>
            )
          })}
          <Button type="button" variant="outline" onClick={() => append(EMPTY_FIELD)}>
            <Plus className="size-4" aria-hidden="true" />
            Add input field
          </Button>
        </fieldset>

        <FormField id="service-reason" label="Reason (recorded in audit log)" error={errors.reason?.message}>
          <Input
            id="service-reason"
            placeholder="Why is this change made?"
            aria-invalid={Boolean(errors.reason)}
            aria-describedby={describedBy('service-reason', errors.reason?.message)}
            {...register('reason')}
          />
        </FormField>
      </form>

      <DialogFooter>
        <Button type="button" variant="outline" onClick={() => onOpenChange(false)} disabled={isSubmitting}>
          Cancel
        </Button>
        <Button type="submit" form="service-form" disabled={isSubmitting}>
          {isSubmitting ? 'Saving...' : isEdit ? 'Save service' : 'Add service'}
        </Button>
      </DialogFooter>
    </>
  )
}
