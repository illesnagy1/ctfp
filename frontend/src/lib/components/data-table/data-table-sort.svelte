<script lang="ts" generics="TData extends RowData">
  import type { RowData, SvelteTable } from '@tanstack/svelte-table';

  import * as Select from '#lib/components/ui/select/index.js';
  import { m } from '#lib/paraglide/messages.js';

  import type { DataTableFeatures } from './features.js';
  import { resolveText } from './types.js';

  /** Sorting without column headers, e.g. in the card view. */
  let { table }: { table: SvelteTable<DataTableFeatures, TData> } = $props();

  const sortable = $derived(table.getAllLeafColumns().filter((c) => c.getCanSort() && c.columnDef.meta?.title));
  const current = $derived(sortable.find((c) => c.id === table.atoms.sorting.get()[0]?.id));
  const label = (column: (typeof sortable)[number]) => resolveText(column.columnDef.meta?.title ?? column.id);

  function sortBy(id: string) {
    const column = sortable.find((c) => c.id === id);
    // Each column's natural first direction, as a header click would: e.g. numbers highest first.
    table.setSorting(column ? [{ id, desc: column.getFirstSortDir() === 'desc' }] : []);
  }
</script>

<Select.Root type="single" value={current?.id ?? ''} onValueChange={sortBy}>
  <Select.Trigger size="sm" class="w-40" aria-label={m.data_table_sort()}>
    {current ? label(current) : m.data_table_sort()}
  </Select.Trigger>
  <Select.Content>
    {#each sortable as column (column.id)}
      <Select.Item value={column.id} label={label(column)} />
    {/each}
  </Select.Content>
</Select.Root>
