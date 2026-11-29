import { renderComponent, type ColumnDef } from '@tanstack/svelte-table';

import { DataTableBadgeCell, sortableColumn, type DataTableFeatures } from '#lib/components/data-table/index.js';
import LocalTime from '#lib/components/local-time.svelte';
import { m } from '#lib/paraglide/messages.js';
import type { SessionInfo } from '#lib/server/session.js';

import SessionActions from './session-actions.svelte';

/** Your signed-in devices, each with a way to log it out. */
export const sessionColumns: ColumnDef<DataTableFeatures, SessionInfo>[] = [
  {
    ...sortableColumn('userAgent', m.sessions_column_user_agent),
    cell: ({ row }) =>
      renderComponent(DataTableBadgeCell, {
        value: row.original.userAgent || '—',
        badge: row.original.current ? m.sessions_current() : undefined,
      }),
  },
  {
    ...sortableColumn('ip', m.sessions_column_ip),
  },
  {
    ...sortableColumn('createdAt', m.sessions_column_created),
    // The raw value is an ISO instant, not the local time shown.
    enableGlobalFilter: false,
    cell: ({ row }) => renderComponent(LocalTime, { value: row.original.createdAt }),
  },
  {
    ...sortableColumn('lastSeenAt', m.sessions_column_last_seen),
    enableGlobalFilter: false,
    cell: ({ row }) => renderComponent(LocalTime, { value: row.original.lastSeenAt }),
  },
  {
    id: 'actions',
    enableSorting: false,
    enableHiding: false,
    cell: ({ row }) => renderComponent(SessionActions, { session: row.original }),
  },
];
