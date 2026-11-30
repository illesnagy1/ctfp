<script lang="ts" generics="TData extends RowData">
  import LayoutGridIcon from '@lucide/svelte/icons/layout-grid';
  import ListIcon from '@lucide/svelte/icons/list';
  import { createTable, FlexRender, type ColumnDef, type RowData } from '@tanstack/svelte-table';
  import { onMount, type Snippet } from 'svelte';
  import { z } from 'zod';

  import { Button } from '#lib/components/ui/button/index.js';
  import * as Table from '#lib/components/ui/table/index.js';
  import { m } from '#lib/paraglide/messages.js';

  import DataTablePagination from './data-table-pagination.svelte';
  import DataTableSort from './data-table-sort.svelte';
  import DataTableToolbar from './data-table-toolbar.svelte';
  import { features, type DataTableFeatures } from './features.js';
  import type { DataTableFilter, DataTableSearch } from './types.js';

  let {
    data,
    columns,
    search,
    filters,
    selectable = true,
    getRowId,
    actions,
    isHighlighted,
    card,
    empty,
    persistKey,
  }: {
    data: TData[];
    columns: ColumnDef<DataTableFeatures, TData>[];
    /** Text search shown in the toolbar. */
    search?: DataTableSearch;
    /** Faceted filters shown in the toolbar. */
    filters?: DataTableFilter[];
    /** Whether rows can be selected; pair it with a `selectColumn()`. */
    selectable?: boolean;
    /**
     * Stable id of a row, e.g. its database id. Without it rows are keyed by index, so after rows are added or removed
     * the selection points at different rows.
     */
    getRowId?: (row: TData) => string;
    /** Extra toolbar content, e.g. a bulk delete for the selected rows. */
    actions?: Snippet<[selected: TData[]]>;
    /** Rows to show with a success background, e.g. solved challenges. */
    isHighlighted?: (row: TData) => boolean;
    /** A row as a card; adds a toolbar button to switch between the table and a grid of these. */
    card?: Snippet<[row: TData]>;
    /** Shown instead of "No results." when no row is left, e.g. a celebration once everything is done. */
    empty?: Snippet;
    /**
     * Keeps the search, filters, sorting, page and view for the rest of the browser session (sessionStorage) under
     * this key, so they're still there after opening a row and coming back.
     */
    persistKey?: string;
  } = $props();

  // The cards show the same rows as the table: searched, filtered, sorted and paged.
  let showCards = $state(false);

  // Orders search results by how well they match (see fuzzySort); hidden, and not searched itself.
  const RELEVANCE = 'relevance';
  const relevanceColumn: ColumnDef<DataTableFeatures, TData> = {
    id: RELEVANCE,
    accessorFn: () => 0,
    sortFn: 'fuzzy',
    enableHiding: false,
    enableGlobalFilter: false,
    enableColumnFilter: false,
  };

  // v9 keeps pagination, sorting, filters, visibility and selection internally, and its reads are rune-reactive.
  const table = createTable({
    features,
    get data() {
      return data;
    },
    get columns() {
      return [...columns, relevanceColumn];
    },
    globalFilterFn: 'fuzzy',
    initialState: { columnVisibility: { [RELEVANCE]: false } },
    get enableRowSelection() {
      return selectable;
    },
    // Falls back to tanstack's default, the row's index path.
    getRowId: (row, index, parent) => getRowId?.(row) ?? (parent ? `${parent.id}.${index}` : String(index)),
  });

  // While searching with no column sorted, the best matches come first; sorting by a column header takes over.
  $effect(() => {
    const searching = String(table.atoms.globalFilter.get() ?? '').trim() !== '';
    const sorting = table.atoms.sorting.get();
    if (searching && sorting.length === 0) table.setSorting([{ id: RELEVANCE, desc: false }]);
    else if (!searching && sorting.some((sort) => sort.id === RELEVANCE)) table.setSorting([]);
  });

  const selected = $derived(table.getFilteredSelectedRowModel().rows.map((row) => row.original));

  // Stored by an earlier visit, possibly of an older version of the page: checked before use.
  const savedSchema = z.object({
    search: z.string(),
    filters: z.array(z.object({ id: z.string(), value: z.unknown() })),
    sorting: z.array(z.object({ id: z.string(), desc: z.boolean() })),
    pagination: z.object({ pageIndex: z.int().min(0), pageSize: z.int().positive() }),
    cards: z.boolean(),
  });
  const storageKey = $derived(persistKey && `data-table:${persistKey}`);
  // Saving waits for the restore, so the first save can't overwrite what's stored with the defaults.
  let restored = $state(false);

  // After mounting: the server renders the defaults, and the stored state only exists in the browser.
  onMount(() => {
    try {
      const stored = storageKey ? sessionStorage.getItem(storageKey) : null;
      const saved = savedSchema.safeParse(JSON.parse(stored ?? 'null'));
      if (saved.success) {
        table.setGlobalFilter(saved.data.search);
        table.setColumnFilters(saved.data.filters);
        table.setSorting(saved.data.sorting);
        table.setPagination(saved.data.pagination);
        showCards = saved.data.cards;
      }
    } catch {
      // Storage blocked (e.g. private mode) or unreadable: start fresh.
    }
    restored = true;
  });

  $effect(() => {
    if (!storageKey || !restored) return;
    const state = {
      search: String(table.atoms.globalFilter.get() ?? ''),
      filters: table.atoms.columnFilters.get(),
      sorting: table.atoms.sorting.get(),
      pagination: table.atoms.pagination.get(),
      cards: showCards,
    };
    try {
      sessionStorage.setItem(storageKey, JSON.stringify(state));
    } catch {
      // Storage blocked or full: the state just isn't kept.
    }
  });
</script>

<div class="space-y-4">
  <DataTableToolbar {table} {search} {filters} viewOptions={!showCards}>
    {#if actions}{@render actions(selected)}{/if}
    <!-- The cards have no column headers to sort by. -->
    {#if card && showCards}<DataTableSort {table} />{/if}
    {#if card}
      {@const label = showCards ? m.data_table_list_view() : m.data_table_card_view()}
      <Button
        variant="outline"
        size="icon-sm"
        aria-label={label}
        title={label}
        onclick={() => (showCards = !showCards)}
      >
        {#if showCards}<ListIcon />{:else}<LayoutGridIcon />{/if}
      </Button>
    {/if}
  </DataTableToolbar>
  {#if card && showCards}
    <div class="grid gap-4 sm:grid-cols-2 lg:grid-cols-3">
      {#each table.getRowModel().rows as row (row.id)}
        {@render card(row.original)}
      {:else}
        <div class="col-span-full flex min-h-24 items-center justify-center text-sm">
          {#if empty}{@render empty()}{:else}{m.data_table_no_results()}{/if}
        </div>
      {/each}
    </div>
  {:else}
    <div class="rounded-md border">
      <Table.Root>
        <Table.Header>
          {#each table.getHeaderGroups() as headerGroup (headerGroup.id)}
            <Table.Row>
              {#each headerGroup.headers as header (header.id)}
                <Table.Head colspan={header.colSpan}>
                  {#if !header.isPlaceholder}
                    <FlexRender {header} />
                  {/if}
                </Table.Head>
              {/each}
            </Table.Row>
          {/each}
        </Table.Header>
        <Table.Body>
          {#each table.getRowModel().rows as row (row.id)}
            <Table.Row
              data-state={row.getIsSelected() && 'selected'}
              data-highlighted={isHighlighted?.(row.original) || undefined}
            >
              {#each row.getVisibleCells() as cell (cell.id)}
                <Table.Cell>
                  <FlexRender {cell} />
                </Table.Cell>
              {/each}
            </Table.Row>
          {:else}
            <Table.Row>
              <Table.Cell colspan={table.getVisibleLeafColumns().length} class="h-24 text-center">
                {#if empty}{@render empty()}{:else}{m.data_table_no_results()}{/if}
              </Table.Cell>
            </Table.Row>
          {/each}
        </Table.Body>
      </Table.Root>
    </div>
  {/if}
  <DataTablePagination {table} showSelection={selectable} />
</div>
