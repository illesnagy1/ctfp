<script lang="ts">
  import PencilIcon from '@lucide/svelte/icons/pencil';
  import PlusIcon from '@lucide/svelte/icons/plus';
  import { toast } from 'svelte-sonner';
  import { superForm, type Infer, type SuperValidated } from 'sveltekit-superforms';
  import { zod4Client } from 'sveltekit-superforms/adapters';

  import { Button } from '#lib/components/ui/button/index.js';
  import { Checkbox } from '#lib/components/ui/checkbox/index.js';
  import { DateTimePicker } from '#lib/components/ui/date-time-picker/index.js';
  import * as Dialog from '#lib/components/ui/dialog/index.js';
  import * as Form from '#lib/components/ui/form/index.js';
  import { Input } from '#lib/components/ui/input/index.js';
  import { MarkdownEditor } from '#lib/components/ui/markdown-editor/index.js';
  import * as Select from '#lib/components/ui/select/index.js';
  import { TagsInput } from '#lib/components/ui/tags-input/index.js';
  import { m } from '#lib/paraglide/messages.js';
  import { getLocale } from '#lib/paraglide/runtime.js';
  import { challengeSchema, decayFunctions } from '#lib/schemas/challenge.js';
  import { duration } from '#lib/time.js';

  import { decayLabel } from './scoring-labels.js';

  let {
    data,
    edit = false,
    knownCategories = [],
  }: {
    /** Empty to add a challenge; the saved one to edit it. */
    data: SuperValidated<Infer<typeof challengeSchema>>;
    /** Edits the challenge through the challenge page's `edit` action, instead of adding one with `create`. */
    edit?: boolean;
    /** Categories already in use, offered as suggestions. */
    knownCategories?: string[];
  } = $props();

  let open = $state(false);

  // Created once from the initial data; superForm keeps it up to date itself.
  // svelte-ignore state_referenced_locally
  const form = superForm(data, {
    validators: zod4Client(challengeSchema),
    // JSON keeps the categories array and the numbers typed; the dialog needs JavaScript anyway.
    dataType: 'json',
    // Editing keeps the saved values for next time; adding starts empty again (see onOpenChange).
    resetForm: false,
    onUpdate({ form: result, result: { type } }) {
      // Field errors (e.g. a taken title) show inline; the rest as a toast. Stays open either way.
      if (result.message) toast.error(result.message);
      else if (type === 'success') {
        const { title } = result.data;
        toast.success(edit ? m.challenges_updated({ title }) : m.challenges_created({ title }));
        open = false;
      }
    },
    // Thrown errors (e.g. 403) would otherwise replace the page with the error page.
    onError({ result }) {
      toast.error(result.error.message);
    },
  });
  const { form: formData, enhance, submitting, delayed } = form;

  function onOpenChange(value: boolean) {
    if (!value) return;
    if (edit) form.reset({ newState: data.data });
    else form.reset({ data: { publishAt: new Date().toISOString() } });
  }
</script>

<Dialog.Root bind:open {onOpenChange}>
  <Dialog.Trigger>
    {#snippet child({ props })}
      {#if edit}
        <Button {...props} variant="outline" size="sm"><PencilIcon />{m.challenges_edit()}</Button>
      {:else}
        <Button {...props}><PlusIcon />{m.challenges_create()}</Button>
      {/if}
    {/snippet}
  </Dialog.Trigger>
  <!-- At most the screen's height; the fields scroll between the fixed title and buttons. -->
  <Dialog.Content class="flex max-h-11/12 flex-col sm:max-w-lg">
    <Dialog.Header>
      <Dialog.Title>{edit ? m.challenges_edit() : m.challenges_create()}</Dialog.Title>
      <Dialog.Description>
        {edit ? m.challenges_edit_description() : m.challenges_create_description()}
      </Dialog.Description>
    </Dialog.Header>
    <form method="post" action={edit ? '?/edit' : '?/create'} class="flex min-h-0 flex-col gap-4" use:enhance>
      <!-- Padded so focus rings aren't clipped; the negative margin keeps the scrollbar at the dialog's edge. -->
      <div class="-mx-6 flex min-h-0 flex-col gap-4 overflow-y-auto px-6 py-1">
        <Form.Field {form} name="title">
          <Form.Control>
            {#snippet children({ props })}
              <Form.Label>{m.challenges_field_title()}</Form.Label>
              <Input {...props} bind:value={$formData.title} />
            {/snippet}
          </Form.Control>
          <Form.FieldErrors />
        </Form.Field>
        <Form.Field {form} name="author">
          <Form.Control>
            {#snippet children({ props })}
              <Form.Label>{m.challenges_field_author()}</Form.Label>
              <Input {...props} bind:value={() => $formData.author ?? '', (v) => ($formData.author = v)} />
            {/snippet}
          </Form.Control>
          <Form.FieldErrors />
        </Form.Field>
        <Form.Field {form} name="description">
          <Form.Control>
            {#snippet children({ props })}
              <Form.Label>{m.challenges_field_description()}</Form.Label>
              <MarkdownEditor
                {...props}
                bind:value={() => $formData.description ?? '', (v) => ($formData.description = v)}
              />
            {/snippet}
          </Form.Control>
          <Form.FieldErrors />
        </Form.Field>
        <Form.Field {form} name="connectionInfo">
          <Form.Control>
            {#snippet children({ props })}
              <Form.Label>{m.challenges_field_connection_info()}</Form.Label>
              <Input
                {...props}
                autocomplete="off"
                spellcheck={false}
                placeholder="nc challenge.example.com 1337"
                bind:value={() => $formData.connectionInfo ?? '', (v) => ($formData.connectionInfo = v)}
              />
            {/snippet}
          </Form.Control>
          <Form.Description>{m.challenges_field_connection_info_hint()}</Form.Description>
          <Form.FieldErrors />
        </Form.Field>
        <Form.Field {form} name="categories">
          <Form.Control>
            {#snippet children({ props })}
              <Form.Label>{m.challenges_field_categories()}</Form.Label>
              <TagsInput
                {...props}
                bind:value={$formData.categories}
                suggestions={knownCategories}
                placeholder={m.challenges_field_categories_placeholder()}
              />
            {/snippet}
          </Form.Control>
          <Form.FieldErrors />
        </Form.Field>
        <Form.Field {form} name="publishAt">
          <Form.Control>
            {#snippet children({ props })}
              <Form.Label>{m.challenges_field_publish_at()}</Form.Label>
              <DateTimePicker
                {...props}
                bind:value={$formData.publishAt}
                locale={getLocale()}
                triggerLabel={m.date_time_picker_pick_date()}
                timeLabel={m.date_time_picker_time()}
              />
            {/snippet}
          </Form.Control>
          <Form.FieldErrors />
        </Form.Field>
        <div class="grid grid-cols-2 gap-4">
          <Form.Field {form} name="maxAttempts">
            <Form.Control>
              {#snippet children({ props })}
                <Form.Label>{m.challenges_field_max_attempts()}</Form.Label>
                <Input
                  {...props}
                  type="number"
                  min={0}
                  step={1}
                  placeholder={m.challenge_details_no_limit()}
                  bind:value={() => $formData.maxAttempts || null, (v) => ($formData.maxAttempts = v ?? 0)}
                />
              {/snippet}
            </Form.Control>
            <Form.FieldErrors />
          </Form.Field>
          <Form.Field {form} name="timeLimit">
            <Form.Control>
              {#snippet children({ props })}
                <Form.Label>{m.challenges_field_time_limit()}</Form.Label>
                <Input
                  {...props}
                  type="number"
                  min={0}
                  step={1}
                  placeholder={m.challenge_details_no_limit()}
                  bind:value={() => $formData.timeLimit || null, (v) => ($formData.timeLimit = v ?? 0)}
                />
              {/snippet}
            </Form.Control>
            {#if $formData.timeLimit > 0}
              <Form.Description>= {duration($formData.timeLimit, getLocale())}</Form.Description>
            {/if}
            <Form.FieldErrors />
          </Form.Field>
          <p class="col-span-2 -mt-2 text-xs text-muted-foreground">{m.challenges_field_limit_hint()}</p>
        </div>
        <div class="grid grid-cols-2 gap-4">
          <Form.Field {form} name="baseValue">
            <Form.Control>
              {#snippet children({ props })}
                <Form.Label>{m.challenges_field_value()}</Form.Label>
                <Input {...props} type="number" min={0} step={1} bind:value={$formData.baseValue} />
              {/snippet}
            </Form.Control>
            <Form.FieldErrors />
          </Form.Field>
          <Form.Field {form} name="decayFun">
            <Form.Control>
              {#snippet children({ props })}
                <Form.Label>{m.challenges_field_decay()}</Form.Label>
                <Select.Root type="single" bind:value={$formData.decayFun} allowDeselect={false}>
                  <Select.Trigger {...props} class="w-full">{decayLabel($formData.decayFun)}</Select.Trigger>
                  <Select.Content>
                    {#each decayFunctions as decay (decay)}
                      <Select.Item value={decay} label={decayLabel(decay)} />
                    {/each}
                  </Select.Content>
                </Select.Root>
              {/snippet}
            </Form.Control>
            <Form.FieldErrors />
          </Form.Field>
          {#if $formData.decayFun !== 'static'}
            <Form.Field {form} name="decayValue">
              <Form.Control>
                {#snippet children({ props })}
                  <Form.Label>{m.challenges_field_decay_value()}</Form.Label>
                  <Input
                    {...props}
                    type="number"
                    min={0}
                    step={1}
                    bind:value={() => $formData.decayValue ?? null, (v) => ($formData.decayValue = v ?? null)}
                  />
                {/snippet}
              </Form.Control>
              <Form.FieldErrors />
            </Form.Field>
            <Form.Field {form} name="minValue">
              <Form.Control>
                {#snippet children({ props })}
                  <Form.Label>{m.challenges_field_min_value()}</Form.Label>
                  <Input
                    {...props}
                    type="number"
                    min={0}
                    step={1}
                    bind:value={() => $formData.minValue ?? null, (v) => ($formData.minValue = v ?? null)}
                  />
                {/snippet}
              </Form.Control>
              <Form.FieldErrors />
            </Form.Field>
          {/if}
        </div>
        <Form.Field {form} name="isVisible">
          <Form.Control>
            {#snippet children({ props })}
              <div class="flex items-center gap-2">
                <Checkbox {...props} bind:checked={$formData.isVisible} />
                <Form.Label>{m.challenges_field_visible()}</Form.Label>
              </div>
            {/snippet}
          </Form.Control>
        </Form.Field>
      </div>
      <Dialog.Footer>
        <Dialog.Close>
          {#snippet child({ props })}
            <Button variant="outline" {...props}>{m.challenges_create_cancel()}</Button>
          {/snippet}
        </Dialog.Close>
        <Form.Button disabled={$submitting} pending={$delayed}>
          {edit ? m.challenges_edit_submit() : m.challenges_create_submit()}
        </Form.Button>
      </Dialog.Footer>
    </form>
  </Dialog.Content>
</Dialog.Root>
