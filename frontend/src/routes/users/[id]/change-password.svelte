<script lang="ts">
  import KeyRoundIcon from '@lucide/svelte/icons/key-round';
  import { toast } from 'svelte-sonner';
  import { superForm, type Infer, type SuperValidated } from 'sveltekit-superforms';
  import { zod4Client } from 'sveltekit-superforms/adapters';

  import { Button } from '#lib/components/ui/button/index.js';
  import * as Dialog from '#lib/components/ui/dialog/index.js';
  import * as Form from '#lib/components/ui/form/index.js';
  import { Input } from '#lib/components/ui/input/index.js';
  import { m } from '#lib/paraglide/messages.js';
  import { changePasswordSchema } from '#lib/schemas/auth.js';

  let { data }: { data: SuperValidated<Infer<typeof changePasswordSchema>> } = $props();

  let open = $state(false);

  // Created once from the initial data; superForm keeps it up to date itself.
  // svelte-ignore state_referenced_locally
  const form = superForm(data, {
    validators: zod4Client(changePasswordSchema),
    onUpdate({ form: result, result: { type } }) {
      // Field errors (e.g. a wrong current password) show inline and keep it open.
      if (result.message) toast.error(result.message);
      else if (type === 'success') {
        toast.success(m.account_password_changed());
        open = false;
      }
    },
    onError({ result }) {
      toast.error(result.error.message);
    },
  });
  const { form: formData, enhance, submitting, delayed } = form;

  // Empty fields and no old errors each time it opens.
  function onOpenChange(value: boolean) {
    if (value) form.reset();
  }
</script>

<Dialog.Root bind:open {onOpenChange}>
  <Dialog.Trigger>
    {#snippet child({ props })}
      <Button variant="outline" class="self-start" {...props}><KeyRoundIcon />{m.account_password_title()}</Button>
    {/snippet}
  </Dialog.Trigger>
  <Dialog.Content>
    <Dialog.Header>
      <Dialog.Title>{m.account_password_title()}</Dialog.Title>
      <Dialog.Description>{m.account_password_description()}</Dialog.Description>
    </Dialog.Header>
    <form method="post" action="?/changePassword" class="flex flex-col gap-4" use:enhance>
      <Form.Field {form} name="currentPassword">
        <Form.Control>
          {#snippet children({ props })}
            <Form.Label>{m.account_password_current()}</Form.Label>
            <Input {...props} type="password" autocomplete="current-password" bind:value={$formData.currentPassword} />
          {/snippet}
        </Form.Control>
        <Form.FieldErrors />
      </Form.Field>
      <Form.Field {form} name="newPassword">
        <Form.Control>
          {#snippet children({ props })}
            <Form.Label>{m.account_password_new()}</Form.Label>
            <Input {...props} type="password" autocomplete="new-password" bind:value={$formData.newPassword} />
          {/snippet}
        </Form.Control>
        <Form.FieldErrors />
      </Form.Field>
      <Form.Field {form} name="confirmPassword">
        <Form.Control>
          {#snippet children({ props })}
            <Form.Label>{m.account_password_confirm()}</Form.Label>
            <Input {...props} type="password" autocomplete="new-password" bind:value={$formData.confirmPassword} />
          {/snippet}
        </Form.Control>
        <Form.FieldErrors />
      </Form.Field>
      <Dialog.Footer>
        <Dialog.Close>
          {#snippet child({ props })}
            <Button variant="outline" {...props}>{m.users_create_cancel()}</Button>
          {/snippet}
        </Dialog.Close>
        <Form.Button disabled={$submitting} pending={$delayed}>{m.account_password_submit()}</Form.Button>
      </Dialog.Footer>
    </form>
  </Dialog.Content>
</Dialog.Root>
