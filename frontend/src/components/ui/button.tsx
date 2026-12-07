import { Button as ButtonPrimitive } from "@base-ui/react/button"
import { cva, type VariantProps } from "class-variance-authority"
import { cn } from "@/lib/utils"

const buttonVariants = cva(
  "group/button inline-flex shrink-0 items-center justify-center rounded-full border border-transparent bg-clip-padding text-[15px] font-semibold whitespace-nowrap transition-all outline-none select-none focus-visible:border-ring focus-visible:ring-2 focus-visible:ring-ring active:not-aria-[haspopup]:translate-y-px disabled:pointer-events-none disabled:opacity-50 aria-invalid:border-destructive aria-invalid:ring-2 aria-invalid:ring-destructive/20 [&_svg]:pointer-events-none [&_svg]:shrink-0 [&_svg:not([class*='size-'])]:size-4",
  {
    variants: {
      variant: {
        default: "bg-primary text-primary-foreground hover:opacity-90",
        secondary:
          "bg-secondary text-secondary-foreground hover:bg-muted",
        outline:
          "border-[1.5px] border-input bg-transparent text-foreground hover:bg-muted",
        ghost:
          "bg-transparent hover:bg-muted hover:text-foreground",
        brand:
          "bg-brand text-white hover:bg-brand-deep",
        destructive:
          "bg-danger-tint text-danger hover:bg-danger/15 focus-visible:border-danger focus-visible:ring-danger/30",
        link: "text-brand-text underline-offset-4 hover:underline",
      },
      size: {
        default: "h-11 gap-2 px-5",
        xs: "h-9 gap-1.5 px-3 text-[13px]",
        sm: "h-11 gap-1.5 px-4 text-[14px]",
        lg: "h-12 gap-2 px-6 text-[15px]",
        icon: "size-11 bg-card text-foreground hover:bg-muted",
        "icon-xs": "size-9",
        "icon-sm": "size-11",
        "icon-lg": "size-12",
      },
    },
    defaultVariants: {
      variant: "default",
      size: "default",
    },
  }
)

function Button({
  className,
  variant = "default",
  size = "default",
  ...props
}: ButtonPrimitive.Props & VariantProps<typeof buttonVariants>) {
  return (
    <ButtonPrimitive
      data-slot="button"
      className={cn(buttonVariants({ variant, size, className }))}
      {...props}
    />
  )
}

export { Button, buttonVariants }
