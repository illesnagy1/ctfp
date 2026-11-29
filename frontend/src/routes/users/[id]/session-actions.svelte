<script lang="ts">
  import { toast } from 'svelte-sonner';

  import { Button } from '#lib/components/ui/button/index.js';
  import { submitAction } from '#lib/form-action.js';
  import { m } from '#lib/paraglide/messages.js';
  import type { SessionInfo } from '#lib/server/session.js';

  let { session }: { session: SessionInfo } = $props();

  let pending = $state(false);

  // The current session's action redirects to /login, which submitAction follows.
  async function logOut() {
    pending = true;
    try {
      await submitAction('?/revokeSession', { id: session.id });
      if (!session.current) toast.success(m.sessions_logged_out());
    } catch (error) {
      toast.error((error as Error).message);
    } finally {
      pending = false;
    }
  }
</script>

<Button variant="destructive" size="sm" disabled={pending} onclick={logOut}>{m.sessions_action_logout()}</Button>
