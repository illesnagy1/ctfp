<script lang="ts">
  import { resolve } from '$app/paths';
  import CircleCheckIcon from '@lucide/svelte/icons/circle-check';
  import Trash2Icon from '@lucide/svelte/icons/trash-2';
  import { onMount } from 'svelte';
  import { toast } from 'svelte-sonner';

  import type { ChallengeResponse } from '#lib/api/index.js';
  import { DataTable, DataTableBadgesCell } from '#lib/components/data-table/index.js';
  import { Badge } from '#lib/components/ui/badge/index.js';
  import { Button } from '#lib/components/ui/button/index.js';
  import * as Card from '#lib/components/ui/card/index.js';
  import { confirmDelete } from '#lib/components/ui/confirm-delete-dialog/index.js';
  import { Label } from '#lib/components/ui/label/index.js';
  import { Progress } from '#lib/components/ui/progress/index.js';
  import { Switch } from '#lib/components/ui/switch/index.js';
  import { submitAction } from '#lib/form-action.js';
  import { m } from '#lib/paraglide/messages.js';

  import ChallengeDialog from './challenge-dialog.svelte';
  import { adminColumns, columns } from './columns.js';
  import DeleteCascadeWarning from './delete-cascade-warning.svelte';

  let { data } = $props();

  const isAdmin = $derived(data.user?.role === 'ADMIN');
  const solvedCount = $derived(data.challenges.filter((c) => c.solved).length);
  // Players only, like the progress bar; guests have nothing solved and admins don't play.
  const isPlayer = $derived(!!data.user && !isAdmin);

  // Kept for the browser session like the table's state (see persistKey), restored once mounted.
  const HIDE_SOLVED_KEY = 'challenges:hide-solved';
  let hideSolved = $state(false);
  let restored = $state(false);
  onMount(() => {
    try {
      hideSolved = sessionStorage.getItem(HIDE_SOLVED_KEY) === 'true';
    } catch {
      // Storage blocked: start with everything shown.
    }
    restored = true;
  });
  $effect(() => {
    if (!restored) return;
    try {
      sessionStorage.setItem(HIDE_SOLVED_KEY, String(hideSolved));
    } catch {
      // Storage blocked: the choice just isn't kept.
    }
  });
  const allSolved = $derived(solvedCount > 0 && solvedCount === data.challenges.length);
  const shown = $derived(hideSolved ? data.challenges.filter((c) => !c.solved) : data.challenges);

  // Filter options are whatever categories the challenges actually use.
  const categories = $derived(
    [...new Set(data.challenges.flatMap((c) => c.categories))].toSorted().map((c) => ({ value: c, label: c })),
  );

  // Read by the details snippet while the dialog is open.
  let toDelete = $state<ChallengeResponse[]>([]);

  function askToDeleteMany(selected: ChallengeResponse[]) {
    toDelete = selected;
    confirmDelete({
      title: m.challenges_delete_many_title({ count: selected.length }),
      description: m.challenges_delete_many_description({ count: selected.length }),
      details: deleteManyDetails,
      input: { confirmationText: m.challenges_delete_many_keyword() },
      onConfirm: async () => {
        await submitAction('?/deleteMany', { ids: selected.map((c) => c.id).join(',') });
        toast.success(m.challenges_deleted_many({ count: selected.length }));
      },
    });
  }
</script>

{#snippet deleteManyDetails()}
  <ul class="max-h-32 list-disc overflow-y-auto pl-5 text-sm">
    {#each toDelete as challenge (challenge.id)}
      <li>{challenge.title}</li>
    {/each}
  </ul>
  <DeleteCascadeWarning />
{/snippet}

{#snippet solvedToggle()}
  <div class="flex items-center gap-2">
    <Switch id="hide-solved" bind:checked={hideSolved} />
    <Label for="hide-solved">{m.challenges_hide_solved()}</Label>
  </div>
{/snippet}

{#snippet challengeCard(challenge: ChallengeResponse)}
  <!-- The title's link covers the whole card (after:inset-0), so anywhere on it opens the challenge. -->
  <Card.Root class="relative" data-highlighted={challenge.solved || undefined}>
    <Card.Header>
      <Card.Title>
        <a
          href={resolve('/challenges/[id]', { id: String(challenge.id) })}
          data-card-link
          class="outline-none after:absolute after:inset-0"
        >
          {challenge.title}
        </a>
      </Card.Title>
      {#if challenge.author}
        <Card.Description>{m.challenge_details_author({ author: challenge.author })}</Card.Description>
      {/if}
      <Card.Action><Badge>{m.challenge_points({ value: challenge.value ?? 0 })}</Badge></Card.Action>
    </Card.Header>
    <Card.Content>
      <div class="flex flex-wrap items-center justify-between gap-2 text-muted-foreground">
        <DataTableBadgesCell badges={challenge.categories} />
        <span class="flex items-center gap-1 tabular-nums">
          {#if challenge.solved}<CircleCheckIcon class="size-4" aria-label={m.challenge_solved()} />{/if}
          {challenge.solves}
          {m.challenges_column_solves()}
        </span>
      </div>
    </Card.Content>
  </Card.Root>
{/snippet}

{#snippet allSolvedMessage()}
  <p class="flex items-center gap-2 rounded-md bg-success px-4 py-3 font-medium">
    <CircleCheckIcon class="size-5" />
    {m.challenges_all_solved()}
  </p>
{/snippet}

{#snippet bulkActions(selected: ChallengeResponse[])}
  {#if selected.length > 0}
    <Button variant="destructive" size="sm" onclick={() => askToDeleteMany(selected)}>
      <Trash2Icon />
      {m.challenges_delete_selected({ count: selected.length })}
    </Button>
  {/if}
{/snippet}

<div class="mx-auto w-full max-w-6xl px-4 py-6">
  <div class="flex items-center justify-between gap-4 pb-4">
    <div class="flex flex-col gap-1">
      <h1 class="text-2xl font-semibold tracking-tight">{m.challenges_title()}</h1>
      {#if isPlayer && data.challenges.length > 0}
        <div class="flex items-center gap-2 text-sm text-muted-foreground">
          <Progress value={solvedCount} max={data.challenges.length} class="w-32" aria-hidden="true" />
          <span class="tabular-nums">
            {m.challenges_progress({ solved: solvedCount, total: data.challenges.length })}
          </span>
        </div>
      {/if}
    </div>
    {#if isAdmin}
      <ChallengeDialog data={data.createForm} knownCategories={categories.map((c) => c.value)} />
    {/if}
  </div>
  <DataTable
    data={shown}
    columns={isAdmin ? adminColumns : columns}
    selectable={isAdmin}
    getRowId={(challenge) => String(challenge.id)}
    isHighlighted={(challenge) => !!challenge.solved}
    actions={isAdmin ? bulkActions : isPlayer ? solvedToggle : undefined}
    card={challengeCard}
    empty={isPlayer && hideSolved && allSolved ? allSolvedMessage : undefined}
    persistKey="challenges"
    search={{ placeholder: m.challenges_filter_placeholder() }}
    filters={[{ column: 'categories', title: m.challenges_column_categories(), options: categories }]}
  />
</div>
