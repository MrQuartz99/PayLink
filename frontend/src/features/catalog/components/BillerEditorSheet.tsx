import { useEffect, useState } from 'react'
import { zodResolver } from '@hookform/resolvers/zod'
import { AlertCircle, Pencil, Plus } from 'lucide-react'
import { Controller, useForm } from 'react-hook-form'
import { toast } from 'sonner'
import { z } from 'zod'
import { Alert, AlertDescription } from '@/components/ui/alert'
import { Badge } from '@/components/ui/badge'
import { Button } from '@/components/ui/button'
import { Input } from '@/components/ui/input'
import {
  Select,
  SelectContent,
  SelectItem,
  SelectTrigger,
  SelectValue,
} from '@/components/ui/select'
import { Separator } from '@/components/ui/separator'
import {
  Sheet,
  SheetContent,
  SheetDescription,
  SheetHeader,
  SheetTitle,
} from '@/components/ui/sheet'
import { Skeleton } from '@/components/ui/skeleton'
import {
  useAdminBiller,
  useCreateBiller,
  useUpdateBiller,
  useUpdateService,
} from '@/features/catalog/api'
import {
  BILLER_CODE_PATTERN,
  CATEGORIES,
  CATEGORY_LABELS,
  describedBy,
  errorMessage,
} from '@/features/catalog/catalogLabels'
import { FormField } from '@/features/catalog/components/FormField'
import { ServiceFormDialog } from '@/features/catalog/components/ServiceFormDialog'
import { ApiError } from '@/shared/api/client'
import type { AdminBillerDetailDto, AdminServiceDto } from '@/shared/api/types/catalog'
import type { BillerCategory } from '@/shared/api/types/common'
import { ConfirmDialog } from '@/shared/components/ConfirmDialog'
import { CopyableId } from '@/shared/components/CopyableId'
import { ErrorState } from '@/shared/components/ErrorState'
import { Money } from '@/shared/components/Money'
import { StatusBadge } from '@/shared/components/StatusBadge'

const CATEGORY_ITEMS = CATEGORIES.map((value) => ({ value, label: CATEGORY_LABELS[value] }))
const categorySchema = z.enum(CATEGORIES as [BillerCategory, ...BillerCategory[]], {
  error: 'Choose a category',
})
const nameSchema = z.string().trim().min(2, 'At least 2 characters').max(80, 'At most 80 characters')

const createSchema = z.object({
  code: z
    .string()
    .trim()
    .regex(BILLER_CODE_PATTERN, '3 to 20 characters: uppercase letters, digits or _, starting with a letter'),
  name: nameSchema,
  category: categorySchema,
  reason: z.string().trim().min(3, 'At least 3 characters').max(200, 'At most 200 characters'),
})
type CreateValues = z.infer<typeof createSchema>

const detailsSchema = z.object({ name: nameSchema, category: categorySchema })
type DetailsValues = z.infer<typeof detailsSchema>

interface CategorySelectProps {
  id: string
  value: BillerCategory | undefined
  onChange: (value: BillerCategory) => void
  invalid: boolean
  describedById?: string
}

function CategorySelect({ id, value, onChange, invalid, describedById }: CategorySelectProps) {
  return (
    <Select
      items={CATEGORY_ITEMS}
      value={value ?? null}
      onValueChange={(next) => {
        if (next) onChange(next as BillerCategory)
      }}
    >
      <SelectTrigger id={id} className="w-full" aria-invalid={invalid} aria-describedby={describedById}>
        <SelectValue placeholder="Choose a category" />
      </SelectTrigger>
      <SelectContent alignItemWithTrigger={false} className="p-1.5">
        {CATEGORY_ITEMS.map((item) => (
          <SelectItem key={item.value} value={item.value}>
            {item.label}
          </SelectItem>
        ))}
      </SelectContent>
    </Select>
  )
}

function CreateBillerForm({ onCreated }: { onCreated: (biller: AdminBillerDetailDto) => void }) {
  const createBiller = useCreateBiller()
  const [formError, setFormError] = useState<string | null>(null)
  const {
    register,
    control,
    handleSubmit,
    setError,
    formState: { errors, isSubmitting },
  } = useForm<CreateValues>({
    resolver: zodResolver(createSchema),
    defaultValues: { code: '', name: '', reason: '' },
  })

  async function onSubmit(values: CreateValues) {
    setFormError(null)
    try {
      const biller = await createBiller.mutateAsync(values)
      toast.success(`${biller.name} created. Add its services next.`)
      onCreated(biller)
    } catch (error) {
      if (error instanceof ApiError && error.code === 'DUPLICATE_BILLER_CODE') {
        setError('code', { message: 'A biller with this code already exists' }, { shouldFocus: true })
        return
      }
      setFormError(errorMessage(error, 'Could not create the biller. Please try again.'))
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
        id="biller-code"
        label="Biller code"
        hint="Used by the integration adapter. Cannot be changed later."
        error={errors.code?.message}
      >
        <Input
          id="biller-code"
          className="font-mono uppercase"
          placeholder="GASCO"
          aria-invalid={Boolean(errors.code)}
          aria-describedby={describedBy('biller-code', errors.code?.message, 'hint')}
          {...register('code', { setValueAs: (value: string) => value.toUpperCase() })}
        />
      </FormField>
      <FormField id="biller-name" label="Name" error={errors.name?.message}>
        <Input
          id="biller-name"
          placeholder="GasCo"
          aria-invalid={Boolean(errors.name)}
          aria-describedby={describedBy('biller-name', errors.name?.message)}
          {...register('name')}
        />
      </FormField>
      <FormField id="biller-category" label="Category" error={errors.category?.message}>
        <Controller
          control={control}
          name="category"
          render={({ field }) => (
            <CategorySelect
              id="biller-category"
              value={field.value}
              onChange={field.onChange}
              invalid={Boolean(errors.category)}
              describedById={describedBy('biller-category', errors.category?.message)}
            />
          )}
        />
      </FormField>
      <FormField id="biller-reason" label="Reason (recorded in audit log)" error={errors.reason?.message}>
        <Input
          id="biller-reason"
          placeholder="New partner signed"
          aria-invalid={Boolean(errors.reason)}
          aria-describedby={describedBy('biller-reason', errors.reason?.message)}
          {...register('reason')}
        />
      </FormField>
      <Button type="submit" disabled={isSubmitting} className="w-full sm:w-auto">
        {isSubmitting ? 'Creating...' : 'Create biller'}
      </Button>
    </form>
  )
}

function ServiceRow({
  service,
  onEdit,
  onToggle,
}: {
  service: AdminServiceDto
  onEdit: () => void
  onToggle: () => void
}) {
  return (
    <li className="space-y-3 rounded-2xl border border-border/60 p-4">
      <div className="flex flex-wrap items-start justify-between gap-3">
        <div className="space-y-1">
          <p className="font-medium">{service.name}</p>
          <p className="font-mono text-[13px] text-muted-foreground">{service.code}</p>
        </div>
        <StatusBadge status={service.active ? 'ACTIVE' : 'DISABLED'} />
      </div>
      <p className="flex flex-wrap items-center gap-1.5 text-[13px] text-muted-foreground">
        <Money value={service.minAmount} size="sm" showCurrency={false} />
        <span aria-hidden="true">–</span>
        <span className="sr-only">to</span>
        <Money value={service.maxAmount} size="sm" />
      </p>
      <ul className="flex flex-wrap gap-1.5" aria-label="Required input fields">
        {service.inputFields.map((field) => (
          <li
            key={field.name}
            title={field.pattern ?? undefined}
            className="rounded-full bg-muted px-2.5 py-0.5 font-mono text-[13px]"
          >
            {field.name}
            {!field.required && <span className="text-muted-foreground"> (optional)</span>}
          </li>
        ))}
      </ul>
      <div className="flex gap-2">
        <Button type="button" variant="outline" size="sm" onClick={onEdit}>
          <Pencil className="size-3.5" aria-hidden="true" />
          Edit
        </Button>
        <Button type="button" variant="ghost" size="sm" onClick={onToggle}>
          {service.active ? 'Disable' : 'Enable'}
        </Button>
      </div>
    </li>
  )
}

function EditBiller({ biller }: { biller: AdminBillerDetailDto }) {
  const updateBiller = useUpdateBiller()
  const updateService = useUpdateService()
  const [pendingDetails, setPendingDetails] = useState<DetailsValues | null>(null)
  const [serviceDialog, setServiceDialog] = useState<{ open: boolean; service: AdminServiceDto | null }>({
    open: false,
    service: null,
  })
  const [toToggle, setToToggle] = useState<AdminServiceDto | null>(null)

  const {
    register,
    control,
    handleSubmit,
    reset,
    formState: { errors, isDirty },
  } = useForm<DetailsValues>({
    resolver: zodResolver(detailsSchema),
    defaultValues: { name: biller.name, category: biller.category },
  })

  useEffect(() => {
    reset({ name: biller.name, category: biller.category })
  }, [biller.name, biller.category, reset])

  async function saveDetails(reason?: string) {
    if (!pendingDetails || !reason) return
    try {
      await updateBiller.mutateAsync({ id: biller.id, ...pendingDetails, reason })
      toast.success('Biller details saved')
      setPendingDetails(null)
    } catch (error) {
      toast.error(errorMessage(error, 'Could not save the biller'))
    }
  }

  async function toggleService(reason?: string) {
    if (!toToggle || !reason) return
    try {
      await updateService.mutateAsync({
        billerId: biller.id,
        serviceId: toToggle.id,
        active: !toToggle.active,
        reason,
      })
      toast.success(`${toToggle.name} ${toToggle.active ? 'disabled' : 'enabled'}`)
      setToToggle(null)
    } catch (error) {
      toast.error(errorMessage(error, 'Could not change the service'))
    }
  }

  return (
    <div className="space-y-6 px-4 pb-6">
      <section aria-labelledby="biller-details-title" className="space-y-4">
        <div className="flex items-center justify-between gap-3">
          <h3 id="biller-details-title" className="text-[15px] font-semibold">
            Details
          </h3>
          <StatusBadge status={biller.active ? 'ACTIVE' : 'DISABLED'} />
        </div>
        <div className="space-y-2">
          <p className="text-sm font-medium">Biller code</p>
          <CopyableId value={biller.code} />
        </div>
        <form noValidate onSubmit={handleSubmit(setPendingDetails)} className="space-y-4">
          <FormField id="edit-biller-name" label="Name" error={errors.name?.message}>
            <Input
              id="edit-biller-name"
              aria-invalid={Boolean(errors.name)}
              aria-describedby={describedBy('edit-biller-name', errors.name?.message)}
              {...register('name')}
            />
          </FormField>
          <FormField id="edit-biller-category" label="Category" error={errors.category?.message}>
            <Controller
              control={control}
              name="category"
              render={({ field }) => (
                <CategorySelect
                  id="edit-biller-category"
                  value={field.value}
                  onChange={field.onChange}
                  invalid={Boolean(errors.category)}
                />
              )}
            />
          </FormField>
          <Button type="submit" variant="outline" disabled={!isDirty}>
            Save changes
          </Button>
        </form>
      </section>

      <Separator />

      <section aria-labelledby="biller-services-title" className="space-y-4">
        <div className="flex items-center justify-between gap-3">
          <h3 id="biller-services-title" className="text-[15px] font-semibold">
            Services
          </h3>
          <Badge variant="secondary">{biller.services.length}</Badge>
        </div>
        {biller.services.length === 0 ? (
          <p className="rounded-2xl bg-muted px-4 py-3 text-[13px] text-muted-foreground">
            No services yet. Customers will not see this biller until it has an active service.
          </p>
        ) : (
          <ul className="space-y-3">
            {biller.services.map((service) => (
              <ServiceRow
                key={service.id}
                service={service}
                onEdit={() => setServiceDialog({ open: true, service })}
                onToggle={() => setToToggle(service)}
              />
            ))}
          </ul>
        )}
        <Button type="button" onClick={() => setServiceDialog({ open: true, service: null })}>
          <Plus className="size-4" aria-hidden="true" />
          Add service
        </Button>
      </section>

      <ServiceFormDialog
        open={serviceDialog.open}
        onOpenChange={(open) => setServiceDialog((current) => ({ ...current, open }))}
        billerId={biller.id}
        billerName={biller.name}
        service={serviceDialog.service}
      />

      <ConfirmDialog
        open={pendingDetails !== null}
        onOpenChange={(open) => {
          if (!open) setPendingDetails(null)
        }}
        title={`Save changes to ${biller.name}?`}
        description="The new name and category are shown to customers straight away."
        confirmLabel="Save changes"
        requireReason
        isPending={updateBiller.isPending}
        onConfirm={saveDetails}
      />

      <ConfirmDialog
        open={toToggle !== null}
        onOpenChange={(open) => {
          if (!open) setToToggle(null)
        }}
        title={toToggle?.active ? `Disable ${toToggle.name}?` : `Enable ${toToggle?.name ?? 'service'}?`}
        description={
          toToggle?.active
            ? 'New inquiries and payments for this service will be blocked. Payments already in progress continue until they finish.'
            : 'Customers can inquire and pay for this service again.'
        }
        confirmLabel={toToggle?.active ? 'Disable service' : 'Enable service'}
        destructive={toToggle?.active ?? false}
        requireReason
        isPending={updateService.isPending}
        onConfirm={toggleService}
      />
    </div>
  )
}

interface BillerEditorSheetProps {
  open: boolean
  onOpenChange: (open: boolean) => void
  /** null creates a new biller; otherwise the biller to edit. */
  billerId: string | null
  onCreated: (billerId: string) => void
}

/** FR-6: create a biller, or edit its details and services. */
export function BillerEditorSheet({ open, onOpenChange, billerId, onCreated }: BillerEditorSheetProps) {
  const billerQuery = useAdminBiller(open ? billerId : null)
  const biller = billerQuery.data

  return (
    <Sheet open={open} onOpenChange={onOpenChange}>
      <SheetContent className="w-full overflow-y-auto data-[side=right]:w-full data-[side=right]:sm:max-w-xl">
        <SheetHeader>
          <SheetTitle className="text-[20px] font-semibold tracking-[-0.02em]">
            {billerId === null ? 'Add biller' : (biller?.name ?? 'Edit biller')}
          </SheetTitle>
          <SheetDescription>
            {billerId === null
              ? 'Create the biller first, then add its services.'
              : 'Edit the details and services. Every change is recorded in the audit log.'}
          </SheetDescription>
        </SheetHeader>

        {billerId === null ? (
          <CreateBillerForm onCreated={(created) => onCreated(created.id)} />
        ) : billerQuery.isError ? (
          <div className="px-4">
            <ErrorState error={billerQuery.error} onRetry={() => void billerQuery.refetch()} />
          </div>
        ) : biller ? (
          <EditBiller biller={biller} />
        ) : (
          <div className="space-y-4 px-4" aria-busy="true" aria-label="Loading biller">
            <Skeleton className="h-10 w-full rounded-xl" />
            <Skeleton className="h-10 w-full rounded-xl" />
            <Skeleton className="h-32 w-full rounded-2xl" />
          </div>
        )}
      </SheetContent>
    </Sheet>
  )
}
