import { useState, type ReactNode } from 'react'
import { zodResolver } from '@hookform/resolvers/zod'
import { AlertCircle, ArrowRight, Eye, EyeOff, ShieldCheck } from 'lucide-react'
import { useForm, type FieldPath } from 'react-hook-form'
import { Link, useNavigate } from 'react-router'
import { toast } from 'sonner'
import { z } from 'zod'
import { Alert, AlertDescription, AlertTitle } from '@/components/ui/alert'
import { Button } from '@/components/ui/button'
import { Card, CardContent, CardDescription, CardHeader, CardTitle } from '@/components/ui/card'
import { Input } from '@/components/ui/input'
import { Label } from '@/components/ui/label'
import { useRegisterCustomer } from '@/features/accounts/api'
import { ApiError } from '@/shared/api/client'
import { PayLinkLogo } from '@/shared/components/PayLinkLogo'

/** Egyptian mobile numbers: 11 digits starting 010, 011, 012 or 015. */
const EGYPT_MOBILE_PATTERN = /^01[0125]\d{8}$/

const registerSchema = z
  .object({
    fullName: z
      .string()
      .trim()
      .min(3, 'Enter your full name (at least 3 characters)')
      .max(100, 'Full name must be at most 100 characters'),
    phone: z
      .string()
      .trim()
      .regex(
        EGYPT_MOBILE_PATTERN,
        'Enter an 11-digit Egyptian mobile number starting with 010, 011, 012 or 015',
      ),
    email: z.email('Enter a valid email address').trim().toLowerCase(),
    password: z
      .string()
      .min(8, 'Password must be at least 8 characters')
      .max(72, 'Password must be at most 72 characters'),
    confirmPassword: z.string().min(1, 'Confirm your password'),
  })
  .refine((values) => values.password === values.confirmPassword, {
    message: 'Passwords do not match',
    path: ['confirmPassword'],
  })

type RegisterFormValues = z.infer<typeof registerSchema>

const FORM_FIELDS: ReadonlyArray<FieldPath<RegisterFormValues>> = [
  'fullName',
  'phone',
  'email',
  'password',
  'confirmPassword',
]

function isFormField(field: string): field is FieldPath<RegisterFormValues> {
  return (FORM_FIELDS as readonly string[]).includes(field)
}

export function RegisterPage() {
  const navigate = useNavigate()
  const registerCustomer = useRegisterCustomer()
  const [showPassword, setShowPassword] = useState(false)
  const [formError, setFormError] = useState<string | null>(null)

  const {
    register,
    handleSubmit,
    setError,
    formState: { errors, isSubmitting },
  } = useForm<RegisterFormValues>({
    resolver: zodResolver(registerSchema),
    defaultValues: { fullName: '', phone: '', email: '', password: '', confirmPassword: '' },
  })

  async function onSubmit(values: RegisterFormValues) {
    setFormError(null)
    try {
      await registerCustomer.mutateAsync({
        fullName: values.fullName,
        phone: values.phone,
        email: values.email,
        password: values.password,
      })
      toast.success('Account created. Sign in with your mobile number.')
      navigate('/login', { replace: true, state: { username: values.phone } })
    } catch (error) {
      if (!(error instanceof ApiError)) {
        setFormError('Could not create your account right now. Please try again.')
        return
      }
      if (error.code === 'DUPLICATE_PHONE') {
        setError('phone', { message: 'This mobile number is already registered' }, { shouldFocus: true })
        return
      }
      if (error.code === 'DUPLICATE_EMAIL') {
        setError('email', { message: 'This email is already registered' }, { shouldFocus: true })
        return
      }
      const fieldErrors = (error.errors ?? []).filter((e) => isFormField(e.field))
      if (fieldErrors.length > 0) {
        fieldErrors.forEach((e, index) =>
          setError(e.field as FieldPath<RegisterFormValues>, { message: e.message }, { shouldFocus: index === 0 }),
        )
        return
      }
      setFormError(error.message)
    }
  }

  const passwordType = showPassword ? 'text' : 'password'

  return (
    <div className="flex min-h-screen flex-col items-center bg-background px-4 py-8 sm:py-12">
      <div className="w-full max-w-lg space-y-6">
        <Link
          to="/login"
          aria-label="PayLink, back to sign in"
          className="inline-flex rounded-md focus-visible:ring-2 focus-visible:ring-ring focus-visible:outline-none"
        >
          <PayLinkLogo />
        </Link>

        <Card>
          <CardHeader>
            <CardTitle className="text-[24px] font-semibold tracking-[-0.02em]">
              Create your PayLink account
            </CardTitle>
            <CardDescription className="text-[14px]">
              Get an EGP wallet and pay electricity, water, mobile and internet bills.
            </CardDescription>
          </CardHeader>
          <CardContent className="space-y-5">
            <div className="flex items-start gap-2.5 rounded-2xl bg-muted px-4 py-3 text-[13px] text-muted-foreground">
              <ShieldCheck className="mt-0.5 size-4 shrink-0 text-brand-text" aria-hidden="true" />
              <p>
                New accounts start at{' '}
                <span className="font-medium text-foreground">Basic verification</span>. An admin can
                verify you later to raise your daily payment limit.
              </p>
            </div>

            {formError && (
              <Alert variant="destructive" className="rounded-2xl">
                <AlertCircle className="size-4" aria-hidden="true" />
                <AlertTitle>Registration failed</AlertTitle>
                <AlertDescription>{formError}</AlertDescription>
              </Alert>
            )}

            <form onSubmit={handleSubmit(onSubmit)} className="space-y-4" noValidate>
              <FormField id="register-full-name" label="Full name" error={errors.fullName?.message}>
                <Input
                  id="register-full-name"
                  autoComplete="name"
                  placeholder="Nadia Hassan"
                  aria-describedby={errors.fullName ? 'register-full-name-error' : undefined}
                  aria-invalid={Boolean(errors.fullName)}
                  {...register('fullName')}
                />
              </FormField>

              <FormField
                id="register-phone"
                label="Mobile number"
                hint="You will use this number to sign in."
                error={errors.phone?.message}
              >
                <Input
                  id="register-phone"
                  type="tel"
                  inputMode="tel"
                  autoComplete="tel"
                  placeholder="01xxxxxxxxx"
                  className="font-mono tabular-nums"
                  aria-describedby={
                    errors.phone ? 'register-phone-error' : 'register-phone-hint'
                  }
                  aria-invalid={Boolean(errors.phone)}
                  {...register('phone')}
                />
              </FormField>

              <FormField id="register-email" label="Email" error={errors.email?.message}>
                <Input
                  id="register-email"
                  type="email"
                  autoComplete="email"
                  placeholder="nadia@example.com"
                  aria-describedby={errors.email ? 'register-email-error' : undefined}
                  aria-invalid={Boolean(errors.email)}
                  {...register('email')}
                />
              </FormField>

              <FormField
                id="register-password"
                label="Password"
                hint="At least 8 characters."
                error={errors.password?.message}
              >
                <div className="relative">
                  <Input
                    id="register-password"
                    type={passwordType}
                    autoComplete="new-password"
                    className="pr-12"
                    aria-describedby={
                      errors.password ? 'register-password-error' : 'register-password-hint'
                    }
                    aria-invalid={Boolean(errors.password)}
                    {...register('password')}
                  />
                  <Button
                    type="button"
                    variant="ghost"
                    size="icon-xs"
                    className="absolute top-1/2 right-1.5 -translate-y-1/2"
                    onClick={() => setShowPassword((prev) => !prev)}
                    aria-label={showPassword ? 'Hide passwords' : 'Show passwords'}
                    aria-pressed={showPassword}
                  >
                    {showPassword ? (
                      <EyeOff className="size-4 text-muted-foreground" aria-hidden="true" />
                    ) : (
                      <Eye className="size-4 text-muted-foreground" aria-hidden="true" />
                    )}
                  </Button>
                </div>
              </FormField>

              <FormField
                id="register-confirm-password"
                label="Confirm password"
                error={errors.confirmPassword?.message}
              >
                <Input
                  id="register-confirm-password"
                  type={passwordType}
                  autoComplete="new-password"
                  aria-describedby={
                    errors.confirmPassword ? 'register-confirm-password-error' : undefined
                  }
                  aria-invalid={Boolean(errors.confirmPassword)}
                  {...register('confirmPassword')}
                />
              </FormField>

              <Button type="submit" className="h-12 w-full" disabled={isSubmitting}>
                {isSubmitting ? 'Creating account...' : 'Create account'}
                <ArrowRight className="size-4" aria-hidden="true" />
              </Button>
            </form>

            <p className="text-center text-[13px] text-muted-foreground">
              Already have an account?{' '}
              <Link to="/login" className="font-semibold text-brand-text hover:underline">
                Sign in
              </Link>
            </p>
          </CardContent>
        </Card>
      </div>
    </div>
  )
}

interface FormFieldProps {
  id: string
  label: string
  hint?: string
  error?: string
  children: ReactNode
}

/** Label, control, then either the error or the hint; ids match the control's aria-describedby. */
function FormField({ id, label, hint, error, children }: FormFieldProps) {
  return (
    <div className="space-y-2">
      <Label htmlFor={id}>{label}</Label>
      {children}
      {error ? (
        <p id={`${id}-error`} className="text-[13px] text-danger">
          {error}
        </p>
      ) : hint ? (
        <p id={`${id}-hint`} className="text-[13px] text-muted-foreground">
          {hint}
        </p>
      ) : null}
    </div>
  )
}
