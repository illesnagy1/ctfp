<script lang="ts">
  import PlugIcon from '@lucide/svelte/icons/plug';
  import { toast } from 'svelte-sonner';

  import { CopyButton } from '#lib/components/ui/copy-button/index.js';
  import { m } from '#lib/paraglide/messages.js';

  /** How to reach the challenge, e.g. `nc host 1337`; shown as is, never as a link. */
  let { value }: { value: string } = $props();

  // The button shows a check when it worked; a failure needs telling what to do instead.
  function onCopy(status: 'success' | 'failure' | undefined) {
    if (status === 'failure') toast.error(m.challenge_connection_copy_failed());
  }
</script>

<section class="flex flex-col gap-3" aria-labelledby="connection-title">
  <h2 id="connection-title" class="flex items-center gap-2 text-sm font-medium">
    <PlugIcon class="size-4" />
    {m.challenge_connection_title()}
  </h2>
  <div class="flex items-center gap-2 rounded-md border p-2 pl-3">
    <code class="min-w-0 flex-1 text-sm break-all">{value}</code>
    <CopyButton text={value} size="icon-sm" aria-label={m.challenge_connection_copy()} {onCopy} />
  </div>
</section>
