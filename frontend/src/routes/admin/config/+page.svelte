<script lang="ts">
  import { goto } from '$app/navigation';
  import { BasicForm } from '@sjsf/form';
  import { createMeta, setupSvelteKitForm } from '@sjsf/sveltekit3/client';
  import { toast } from 'svelte-sonner';

  import { Button } from '#lib/components/ui/button/index.js';
  import { confirmDelete } from '#lib/components/ui/confirm-delete-dialog/index.js';
  import { Input } from '#lib/components/ui/input/index.js';
  import { Label } from '#lib/components/ui/label/index.js';
  import { m } from '#lib/paraglide/messages.js';
  import { adaptSettings, settingsUiSchema } from '#lib/schemas/settings.js';
  import * as defaults from '#lib/sjsf/defaults.js';

  import type { ActionData, PageData } from './$types';

  const meta = createMeta<ActionData, PageData>().settingsForm;

  // Every field comes from the api's Settings schema; see src/lib/schemas/settings.ts.
  const { form } = setupSvelteKitForm(meta, {
    ...defaults,
    ...adaptSettings(),
    uiSchema: settingsUiSchema(),
    // On success sjsf resets the form, to the values it was created with: the ones before this save.
    reset: false,
    onSuccess: (result) => {
      if (result.type === 'success') toast.success(m.settings_saved());
    },
    onFailure: () => toast.error(m.settings_save_failed()),
  });

  // SvelteKit answers a thrown error() as JSON, `{ message }`, when asked for JSON.
  async function errorMessage(response: Response, fallback: string) {
    const body: unknown = await response.json().catch(() => undefined);
    const message = typeof body === 'object' && body !== null && 'message' in body ? body.message : undefined;
    return typeof message === 'string' ? message : fallback;
  }

  let importFiles = $state<FileList>();
  let importPassword = $state('');
  const importFile = $derived(importFiles?.[0]);

  function askToImport() {
    const file = importFile;
    if (!file) return;
    confirmDelete({
      title: m.settings_import_confirm_title(),
      description: m.settings_import_confirm_description(),
      // Replaces everything, so make it deliberate.
      input: { confirmationText: m.settings_import_keyword() },
      confirm: { text: m.settings_import_button() },
      onConfirm: async () => {
        const body = new FormData();
        if (importPassword) body.set('password', importPassword);
        // The file goes last: the api reads the password before it needs to open the archive.
        body.set('file', file);
        const response = await fetch('/admin/config/import', {
          method: 'POST',
          body,
          headers: { accept: 'application/json' },
        });
        if (!response.ok) throw new Error(await errorMessage(response, m.settings_import_failed()));
        // The server dropped the session: the imported users replaced this one.
        await goto('/login', { invalidateAll: true });
        toast.success(m.settings_import_done());
      },
    });
  }

  function askToReset() {
    confirmDelete({
      title: m.settings_reset_confirm_title(),
      description: m.settings_reset_confirm_description(),
      // Wipes everything, so make it deliberate.
      input: { confirmationText: m.settings_reset_keyword() },
      confirm: { text: m.settings_reset_button() },
      onConfirm: async () => {
        const response = await fetch('/admin/config/reset', {
          method: 'POST',
          headers: { accept: 'application/json' },
        });
        if (!response.ok) throw new Error(await errorMessage(response, m.settings_reset_failed()));
        // The reset deleted this admin too, and the server dropped the session.
        await goto('/login', { invalidateAll: true });
        toast.success(m.settings_reset_done());
      },
    });
  }
</script>

<div class="mx-auto w-full max-w-2xl px-4 py-6">
  <h1 class="pb-4 text-2xl font-semibold tracking-tight">{m.settings_title()}</h1>
  <BasicForm {form} method="POST" novalidate />

  <section class="mt-10 flex flex-col gap-3 rounded-lg border p-4">
    <h2 class="text-lg font-semibold">{m.settings_backup_title()}</h2>
    <p class="text-sm text-muted-foreground">{m.settings_backup_description()}</p>

    <!-- A plain form post: the browser saves the response as a file. -->
    <form method="POST" action="/admin/config/export" class="flex flex-col gap-2">
      <Label for="export-password">{m.settings_backup_password()}</Label>
      <Input id="export-password" name="password" type="password" autocomplete="new-password" />
      <Button type="submit" variant="outline" class="self-start">{m.settings_backup_export()}</Button>
    </form>

    <div class="flex flex-col gap-2">
      <Label for="import-file">{m.settings_backup_file()}</Label>
      <Input id="import-file" type="file" accept=".zip,application/zip" bind:files={importFiles} />
      <Label for="import-password">{m.settings_backup_password_import()}</Label>
      <Input id="import-password" type="password" autocomplete="off" bind:value={importPassword} />
      <Button variant="outline" class="self-start" disabled={!importFile} onclick={askToImport}>
        {m.settings_import_button()}
      </Button>
    </div>
  </section>

  <section class="mt-10 flex flex-col gap-3 rounded-lg border border-destructive/50 p-4">
    <h2 class="text-lg font-semibold text-destructive">{m.settings_reset_title()}</h2>
    <p class="text-sm text-muted-foreground">{m.settings_reset_description()}</p>
    <Button variant="destructive" class="self-start" onclick={askToReset}>{m.settings_reset_button()}</Button>
  </section>
</div>
