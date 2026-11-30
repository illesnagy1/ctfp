import { createRawSnippet } from 'svelte';
import { beforeEach, describe, expect, it } from 'vitest';
import { render } from 'vitest-browser-svelte';

import { sortableColumn } from './columns.js';
import DataTable from './data-table.svelte';

type Row = { name: string };

const props = {
  data: [{ name: 'alpha' }, { name: 'beta' }] satisfies Row[],
  columns: [sortableColumn<Row>('name', 'Name')],
  search: { placeholder: 'Search' },
  card: createRawSnippet((row: () => Row) => ({ render: () => `<article>${row().name}</article>` })),
  persistKey: 'spec',
};

describe('DataTable', () => {
  beforeEach(() => sessionStorage.clear());

  it('keeps the search and the card view after leaving and coming back', async () => {
    const first = await render(DataTable<Row>, { props });
    await first.getByPlaceholder('Search').fill('beta');
    await first.getByRole('button', { name: 'Show as cards' }).click();
    await expect.element(first.getByRole('article')).toHaveTextContent('beta');
    await first.unmount();

    const again = await render(DataTable<Row>, { props });
    await expect.element(again.getByPlaceholder('Search')).toHaveValue('beta');
    await expect.element(again.getByRole('article')).toHaveTextContent('beta');
    expect(again.getByText('alpha').elements()).toHaveLength(0);
  });

  it('starts fresh when the stored state is from something else', async () => {
    sessionStorage.setItem('data-table:spec', JSON.stringify({ search: 42 }));
    const screen = await render(DataTable<Row>, { props });
    await expect.element(screen.getByPlaceholder('Search')).toHaveValue('');
    await expect.element(screen.getByRole('table')).toBeVisible();
  });
});
