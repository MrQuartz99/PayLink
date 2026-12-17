import { useState } from 'react'
import { zodResolver } from '@hookform/resolvers/zod'
import { AlertCircle, ArrowRight, Eye, EyeOff, ShieldCheck } from 'lucide-react'
import { useForm } from 'react-hook-form'
import { Link, useLocation, useNavigate, useSearchParams } from 'react-router'
import { z } from 'zod'
import { Alert, AlertDescription, AlertTitle } from '@/components/ui/alert'
import { Badge } from '@/components/ui/badge'
import { Button } from '@/components/ui/button'
import { Card, CardContent, CardDescription, CardHeader, CardTitle } from '@/components/ui/card'
import { Input } from '@/components/ui/input'
import { Label } from '@/components/ui/label'
import { ApiError, apiClient } from '@/shared/api/client'
import { roleHomePath, setAuthSession, type UserRole } from '@/shared/auth/authStore'
import { PayLinkLogo } from '@/shared/components/PayLinkLogo'

const loginSchema = z.object({
  username: z.string().trim().min(1, 'Username is required'),
  password: z.string().min(1, 'Password is required'),
})

type LoginFormValues = z.infer<typeof loginSchema>

interface MeResponse {
  username: string
  displayName: string
  role: UserRole
  subjectId: string
}

const DEMO_ACCOUNTS: { label: string; username: string; role: UserRole }[] = [
  { label: 'Customer', username: 'customer', role: 'CUSTOMER' },
  { label: 'Agent', username: 'agent', role: 'AGENT' },
  { label: 'Support', username: 'support', role: 'SUPPORT' },
  { label: 'Admin', username: 'admin', role: 'ADMIN' },
]

const HERO_GRADIENT =
  'linear-gradient(90deg, var(--brand-deep) 0%, transparent 55%), radial-gradient(90% 120% at 88% 8%, var(--brand-glow) 0%, var(--brand) 42%, var(--brand-deep) 100%)'

export function LoginPage() {
  const navigate = useNavigate()
  const [searchParams] = useSearchParams()
  // Set by RegisterPage after a successful sign-up (router state, never the URL).
  const registeredUsername = (useLocation().state as { username?: string } | null)?.username
  const [showPassword, setShowPassword] = useState(false)
  const [loginError, setLoginError] = useState<string | null>(null)
  const useMocks = import.meta.env.VITE_USE_MOCKS === 'true'

  const {
    register,
    handleSubmit,
    setValue,
    formState: { errors, isSubmitting },
  } = useForm<LoginFormValues>({
    resolver: zodResolver(loginSchema),
    defaultValues: { username: registeredUsername ?? '', password: '' },
  })

  function fillDemoAccount(username: string) {
    setValue('username', username, { shouldValidate: true })
    setValue('password', 'demo', { shouldValidate: true })
    setLoginError(null)
  }

  async function onSubmit(values: LoginFormValues) {
    setLoginError(null)
    const token = window.btoa(`${values.username}:${values.password}`)
    try {
      const me = await apiClient.get<MeResponse>('/me', {
        basicAuthToken: token,
        skipAuthRedirect: true,
      })
      setAuthSession({
        username: me.username,
        displayName: me.displayName,
        role: me.role,
        subjectId: me.subjectId,
        token,
      })
      const next = searchParams.get('next')
      const destination =
        next && next.startsWith('/') ? next : roleHomePath(me.role)
      navigate(destination, { replace: true })
    } catch (error) {
      if (error instanceof ApiError && error.status === 401) {
        setLoginError('Invalid username or password. Try one of the demo accounts below.')
      } else if (error instanceof ApiError) {
        setLoginError(error.message)
      } else {
        setLoginError('Could not sign in right now. Please try again.')
      }
    }
  }

  return (
    <div className="grid min-h-screen bg-background lg:grid-cols-2">
      {/* Brand panel: 30% band on mobile, full-height hero panel on desktop */}
      <div
        className="relative flex min-h-[230px] flex-col justify-between overflow-hidden p-6 text-white lg:min-h-screen lg:p-12"
        style={{ background: HERO_GRADIENT }}
      >
        <svg
          viewBox="0 0 420 320"
          width="420"
          height="320"
          className="pointer-events-none absolute -right-10 bottom-8 hidden opacity-90 lg:block"
          aria-hidden="true"
        >
          <circle cx="250" cy="150" r="200" fill="none" stroke="rgba(255,255,255,0.16)" strokeWidth="1.5" />
          <circle cx="250" cy="150" r="150" fill="none" stroke="rgba(255,255,255,0.20)" strokeWidth="1.5" />
          <circle cx="250" cy="150" r="100" fill="none" stroke="rgba(255,255,255,0.24)" strokeWidth="1.5" />
          <g transform="rotate(-14 260 150)">
            <rect x="150" y="70" width="230" height="146" rx="22" fill="#141414" />
            <rect x="174" y="98" width="38" height="28" rx="7" fill="#E8C08A" />
            <path d="M174 112h38M193 98v28" stroke="#B98F58" strokeWidth="1.5" />
            <text x="174" y="186" fill="#ffffff" fontSize="15" fontWeight="600" letterSpacing="2">
              •••• 4821
            </text>
            <circle cx="338" cy="190" r="12" fill="#FF5A1F" />
            <circle cx="352" cy="190" r="12" fill="#FFC08A" fillOpacity="0.85" />
          </g>
        </svg>

        <div className="relative flex items-center justify-between">
          <PayLinkLogo inverted />
          {useMocks && (
            <Badge className="bg-white/20 text-white">Mock data</Badge>
          )}
        </div>

        <div className="relative max-w-md space-y-3 pt-6 lg:pt-0">
          <h1 className="text-[32px] leading-[1.05] font-medium tracking-[-0.035em] lg:text-[46px]">
            Pay every bill from one wallet
          </h1>
          <p className="text-[15px] text-white/85">
            Electricity, water, mobile top-up, and internet in EGP with clear fees and ledger safety.
          </p>
        </div>

        <div className="relative hidden items-center gap-2 text-[13px] text-white/80 lg:flex">
          <ShieldCheck className="size-4 shrink-0" aria-hidden="true" />
          <span>Every transaction is ledger-backed and audited.</span>
        </div>
      </div>

      {/* Form panel */}
      <div className="flex items-center justify-center p-6 lg:p-12">
        <div className="w-full max-w-md">
          <Card>
            <CardHeader>
              <CardTitle className="text-[24px] font-semibold tracking-[-0.02em]">
                Sign in to PayLink
              </CardTitle>
              <CardDescription className="text-[14px]">
                Enter your credentials or choose a demo role below.
              </CardDescription>
            </CardHeader>
            <CardContent className="space-y-5">
              {loginError && (
                <Alert variant="destructive" className="rounded-2xl">
                  <AlertCircle className="size-4" aria-hidden="true" />
                  <AlertTitle>Sign-in failed</AlertTitle>
                  <AlertDescription>{loginError}</AlertDescription>
                </Alert>
              )}

              <form onSubmit={handleSubmit(onSubmit)} className="space-y-4" noValidate>
                <div className="space-y-2">
                  <Label htmlFor="login-username">Username</Label>
                  <Input
                    id="login-username"
                    autoComplete="username"
                    placeholder="customer"
                    aria-describedby={errors.username ? 'login-username-error' : undefined}
                    aria-invalid={Boolean(errors.username)}
                    {...register('username')}
                  />
                  {errors.username && (
                    <p id="login-username-error" className="text-[13px] text-danger">
                      {errors.username.message}
                    </p>
                  )}
                </div>

                <div className="space-y-2">
                  <Label htmlFor="login-password">Password</Label>
                  <div className="relative">
                    <Input
                      id="login-password"
                      type={showPassword ? 'text' : 'password'}
                      autoComplete="current-password"
                      placeholder="••••"
                      className="pr-12"
                      aria-describedby={errors.password ? 'login-password-error' : undefined}
                      aria-invalid={Boolean(errors.password)}
                      {...register('password')}
                    />
                    <Button
                      type="button"
                      variant="ghost"
                      size="icon-xs"
                      className="absolute top-1/2 right-1.5 -translate-y-1/2"
                      onClick={() => setShowPassword((prev) => !prev)}
                      aria-label={showPassword ? 'Hide password' : 'Show password'}
                    >
                      {showPassword ? (
                        <EyeOff className="size-4 text-muted-foreground" aria-hidden="true" />
                      ) : (
                        <Eye className="size-4 text-muted-foreground" aria-hidden="true" />
                      )}
                    </Button>
                  </div>
                  {errors.password && (
                    <p id="login-password-error" className="text-[13px] text-danger">
                      {errors.password.message}
                    </p>
                  )}
                </div>

                <Button type="submit" className="h-12 w-full" disabled={isSubmitting}>
                  {isSubmitting ? 'Signing in...' : 'Sign in'}
                  <ArrowRight className="size-4" aria-hidden="true" />
                </Button>
              </form>

              <div className="space-y-2.5 border-t border-border/60 pt-4">
                <p className="text-[13px] font-medium text-muted-foreground">
                  Demo accounts (password: <code className="font-mono">demo</code>)
                </p>
                <div className="flex flex-wrap gap-2">
                  {DEMO_ACCOUNTS.map((acct) => (
                    <Button
                      key={acct.username}
                      type="button"
                      variant="ghost"
                      size="sm"
                      className="bg-muted hover:bg-muted/80"
                      onClick={() => fillDemoAccount(acct.username)}
                    >
                      {acct.label}
                    </Button>
                  ))}
                </div>
              </div>

              <p className="text-center text-[13px] text-muted-foreground">
                New customer?{' '}
                <Link to="/register" className="font-semibold text-brand-text hover:underline">
                  Create an account
                </Link>
              </p>
            </CardContent>
          </Card>
        </div>
      </div>
    </div>
  )
}
