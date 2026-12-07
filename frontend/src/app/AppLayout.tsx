import { useState } from 'react'
import { Bell, LogOut, Menu, Moon, Search, Sun } from 'lucide-react'
import { Link, NavLink, Outlet, useLocation, useNavigate } from 'react-router'
import { NAV_GROUPS, NAV_ITEMS } from '@/app/navConfig'
import { Badge } from '@/components/ui/badge'
import { Button } from '@/components/ui/button'
import {
  DropdownMenu,
  DropdownMenuContent,
  DropdownMenuGroup,
  DropdownMenuItem,
  DropdownMenuLabel,
  DropdownMenuSeparator,
  DropdownMenuTrigger,
} from '@/components/ui/dropdown-menu'
import { ScrollArea } from '@/components/ui/scroll-area'
import { Sheet, SheetContent, SheetTitle, SheetTrigger } from '@/components/ui/sheet'
import { cn } from '@/lib/utils'
import { clearAuthSession, getAuthSession, roleHomePath } from '@/shared/auth/authStore'
import { PayLinkLogo } from '@/shared/components/PayLinkLogo'
import { useTheme } from '@/shared/theme'

function initialsOf(name: string): string {
  const parts = name.trim().split(/\s+/)
  if (parts.length === 0) return 'PL'
  if (parts.length === 1) return parts[0].slice(0, 2).toUpperCase()
  return (parts[0][0] + parts[parts.length - 1][0]).toUpperCase()
}

export function AppLayout() {
  const session = getAuthSession()
  const navigate = useNavigate()
  const location = useLocation()
  const { theme, toggleTheme } = useTheme()
  const [mobileOpen, setMobileOpen] = useState(false)
  const useMocks = import.meta.env.VITE_USE_MOCKS === 'true'

  const role = session?.role
  const isStaff = role === 'SUPPORT' || role === 'ADMIN'
  const visibleItems = role ? NAV_ITEMS.filter((item) => item.roles.includes(role)) : []
  const homePath = role ? roleHomePath(role) : '/login'

  function handleSignOut() {
    clearAuthSession()
    navigate('/login', { replace: true })
  }

  function renderUserControls() {
    return (
      <div className="flex items-center gap-2">
        {useMocks && (
          <Badge className="bg-warning-tint text-warning">Mock data</Badge>
        )}

        {!isStaff && (
          <>
            <Button
              variant="secondary"
              size="icon"
              nativeButton={false}
              render={<Link to="/billers" />}
              aria-label="Search billers"
            >
              <Search className="size-5" aria-hidden="true" />
            </Button>
            {role === 'CUSTOMER' && (
              <Button
                variant="secondary"
                size="icon"
                className="relative"
                nativeButton={false}
                render={<Link to="/notifications" />}
                aria-label="Notifications"
              >
                <Bell className="size-5" aria-hidden="true" />
                <span
                  className="absolute top-2.5 right-2.5 size-2 rounded-full border-2 border-card bg-brand"
                  aria-hidden="true"
                />
              </Button>
            )}
          </>
        )}

        {session && (
          <DropdownMenu>
            <DropdownMenuTrigger
              render={
                <button
                  type="button"
                  aria-label={`Account menu for ${session.displayName}`}
                  className="grid size-11 shrink-0 place-items-center rounded-full text-[14px] font-semibold text-[#3A1A08] outline-none transition-transform focus-visible:ring-2 focus-visible:ring-ring active:scale-[0.98]"
                  style={{
                    background: 'linear-gradient(135deg, var(--brand-glow), #F08A5D)',
                  }}
                />
              }
            >
              {initialsOf(session.displayName)}
            </DropdownMenuTrigger>
            <DropdownMenuContent align="end" className="w-56 rounded-2xl p-2">
              <DropdownMenuGroup>
                <DropdownMenuLabel className="px-3 py-2">
                  <p className="text-[15px] font-semibold">{session.displayName}</p>
                  <p className="text-[13px] font-normal text-muted-foreground">
                    @{session.username} · {session.role}
                  </p>
                </DropdownMenuLabel>
              </DropdownMenuGroup>
              <DropdownMenuSeparator />
              <DropdownMenuItem onClick={toggleTheme} className="min-h-11 rounded-xl px-3">
                {theme === 'dark' ? (
                  <Sun className="mr-2 size-4" aria-hidden="true" />
                ) : (
                  <Moon className="mr-2 size-4" aria-hidden="true" />
                )}
                {theme === 'dark' ? 'Light theme' : 'Dark theme'}
              </DropdownMenuItem>
              <DropdownMenuItem onClick={handleSignOut} className="min-h-11 rounded-xl px-3">
                <LogOut className="mr-2 size-4" aria-hidden="true" />
                Sign out
              </DropdownMenuItem>
            </DropdownMenuContent>
          </DropdownMenu>
        )}
      </div>
    )
  }

  function renderStaffSidebarLinks(onSelect?: () => void) {
    return (
      <nav aria-label="Staff navigation" className="space-y-5 px-3 py-4">
        {NAV_GROUPS.map((group) => {
          const items = visibleItems.filter((item) => item.group === group)
          if (items.length === 0) return null
          return (
            <div key={group} className="space-y-1.5">
              <p className="px-3 text-[13px] font-medium text-muted-foreground">{group}</p>
              <ul className="space-y-1">
                {items.map((item) => {
                  const Icon = item.icon
                  return (
                    <li key={item.path}>
                      <NavLink
                        to={item.path}
                        onClick={onSelect}
                        className={({ isActive }) =>
                          cn(
                            'flex min-h-11 items-center gap-3 rounded-full px-4 py-2.5 text-[14px] font-medium transition-colors duration-150 focus-visible:ring-2 focus-visible:ring-ring focus-visible:outline-none',
                            isActive
                              ? 'bg-primary text-primary-foreground'
                              : 'text-foreground/80 hover:bg-card hover:text-foreground',
                          )
                        }
                      >
                        <Icon className="size-4 shrink-0" aria-hidden="true" />
                        <span>{item.label}</span>
                      </NavLink>
                    </li>
                  )
                })}
              </ul>
            </div>
          )
        })}
      </nav>
    )
  }

  if (isStaff) {
    const currentNav = visibleItems.find((item) => location.pathname.startsWith(item.path))
    return (
      <div className="flex min-h-screen bg-background text-foreground">
        <aside className="hidden w-[248px] shrink-0 flex-col bg-background lg:flex">
          <div className="flex h-20 items-center px-6">
            <Link
              to={homePath}
              className="rounded-xl focus-visible:ring-2 focus-visible:ring-ring focus-visible:outline-none"
            >
              <PayLinkLogo />
            </Link>
          </div>
          <ScrollArea className="flex-1">{renderStaffSidebarLinks()}</ScrollArea>
        </aside>

        <div className="flex min-w-0 flex-1 flex-col">
          <header className="flex h-20 items-center justify-between gap-4 px-4 sm:px-8">
            <div className="flex items-center gap-3">
              <Sheet open={mobileOpen} onOpenChange={setMobileOpen}>
                <SheetTrigger
                  render={
                    <Button
                      type="button"
                      variant="secondary"
                      size="icon"
                      className="lg:hidden"
                      aria-label="Open navigation menu"
                    />
                  }
                >
                  <Menu className="size-5" aria-hidden="true" />
                </SheetTrigger>
                <SheetContent side="left" className="w-[260px] bg-background p-0">
                  <SheetTitle className="sr-only">PayLink Navigation</SheetTitle>
                  <div className="flex h-20 items-center px-6">
                    <PayLinkLogo />
                  </div>
                  <ScrollArea className="h-[calc(100vh-5rem)]">
                    {renderStaffSidebarLinks(() => setMobileOpen(false))}
                  </ScrollArea>
                </SheetContent>
              </Sheet>
              {currentNav && (
                <span className="text-[14px] font-medium text-muted-foreground lg:hidden">
                  {currentNav.label}
                </span>
              )}
            </div>

            {renderUserControls()}
          </header>

          <main className="mx-auto w-full max-w-[1376px] flex-1 px-4 pb-8 sm:px-8">
            <Outlet />
          </main>
        </div>
      </div>
    )
  }

  return (
    <div className="min-h-screen bg-background text-foreground">
      <div className="mx-auto flex min-h-screen max-w-[1376px] flex-col gap-[22px] px-4 pt-6 pb-24 sm:px-8 md:pb-8">
        <header className="flex flex-wrap items-center justify-between gap-4">
          <Link
            to={homePath}
            className="rounded-xl focus-visible:ring-2 focus-visible:ring-ring focus-visible:outline-none"
          >
            <PayLinkLogo />
          </Link>

          <nav
            aria-label="Main"
            className="hidden items-center gap-1 rounded-full bg-card p-1.5 md:flex"
          >
            {visibleItems.map((item) => (
              <NavLink
                key={item.path}
                to={item.path}
                className={({ isActive }) =>
                  cn(
                    'flex min-h-11 items-center rounded-full px-[18px] py-2 text-[14px] font-medium transition-colors duration-150 focus-visible:ring-2 focus-visible:ring-ring focus-visible:outline-none',
                    isActive
                      ? 'bg-primary text-primary-foreground'
                      : 'text-foreground hover:bg-muted',
                  )
                }
              >
                {item.label}
              </NavLink>
            ))}
          </nav>

          {renderUserControls()}
        </header>

        <main className="flex-1">
          <Outlet />
        </main>
      </div>

      {/* Mobile bottom tab bar */}
      <nav
        aria-label="Mobile navigation"
        className="fixed inset-x-0 bottom-0 z-40 rounded-t-3xl bg-card px-3 pt-2 pb-[max(0.625rem,env(safe-area-inset-bottom))] shadow-[0_-10px_30px_-15px_rgba(0,0,0,0.18)] md:hidden"
      >
        <ul
          className={cn(
            'grid gap-1',
            visibleItems.length <= 2 ? 'grid-cols-2' : 'grid-cols-4',
          )}
        >
          {visibleItems.slice(0, 4).map((item) => {
            const Icon = item.icon
            return (
              <li key={item.path}>
                <NavLink
                  to={item.path}
                  className={({ isActive }) =>
                    cn(
                      'flex min-h-11 flex-col items-center justify-center gap-1 rounded-full px-2 py-1.5 text-[13px] font-medium transition-colors focus-visible:ring-2 focus-visible:ring-ring focus-visible:outline-none',
                      isActive
                        ? 'bg-primary text-primary-foreground'
                        : 'text-muted-foreground hover:text-foreground',
                    )
                  }
                >
                  <Icon className="size-4 shrink-0" aria-hidden="true" />
                  <span className="truncate">{item.label}</span>
                </NavLink>
              </li>
            )
          })}
        </ul>
      </nav>
    </div>
  )
}
