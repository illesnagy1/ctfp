<script lang="ts">
  import type { HTMLAttributes } from 'svelte/elements';

  import { cn, type WithElementRef } from '#lib/utils.js';

  let {
    ref = $bindable(null),
    class: className,
    children,
    size = 'default',
    ...restProps
  }: WithElementRef<HTMLAttributes<HTMLDivElement>> & { size?: 'default' | 'sm' } = $props();
</script>

<!-- `data-highlighted` marks cards to stand out positively, e.g. solved challenges, like table rows. A link marked
     `data-card-link` that covers the card (e.g. `after:absolute after:inset-0`) gets its hover and focus shown here. -->
<div
  bind:this={ref}
  data-slot="card"
  data-size={size}
  class={cn(
    'group/card flex flex-col gap-(--card-spacing) overflow-hidden rounded-xl bg-card py-(--card-spacing) text-sm text-card-foreground shadow-xs ring-1 ring-foreground/10 transition-shadow [--card-spacing:--spacing(6)] has-[a[data-card-link]:focus-visible]:ring-2 has-[a[data-card-link]:focus-visible]:ring-ring has-[a[data-card-link]:hover]:shadow-md has-[>img:first-child]:pt-0 data-highlighted:bg-success data-[size=sm]:[--card-spacing:--spacing(4)] *:[img:first-child]:rounded-t-xl *:[img:last-child]:rounded-b-xl',
    className,
  )}
  {...restProps}
>
  {@render children?.()}
</div>
