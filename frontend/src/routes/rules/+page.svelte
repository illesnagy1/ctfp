<script lang="ts">
  import { m } from '#lib/paraglide/messages.js';

  let { data } = $props();
</script>

<svelte:head>
  <title>{m.rules_title()}</title>
</svelte:head>

<main class="mx-auto w-full max-w-3xl px-4 py-8">
  <h1 class="mb-6 text-3xl font-bold tracking-tight">{m.rules_title()}</h1>
  {#if data.rulesHtml}
    <div class="prose max-w-none dark:prose-invert">
      <!-- eslint-disable-next-line svelte/no-at-html-tags -- sanitized by renderMarkdown in +page.server.ts -->
      {@html data.rulesHtml}
    </div>
  {:else}
    <p class="text-muted-foreground">{m.rules_empty()}</p>
  {/if}
</main>
