import { error, fail, redirect, type RequestEvent } from '@sveltejs/kit';
import { setError, superValidate } from 'sveltekit-superforms';
import { zod4 } from 'sveltekit-superforms/adapters';

import {
  getAdminUser,
  listUserSubmissions,
  getUser,
  getMe,
  listMySubmissions,
  patchUser,
  patchMe,
  deleteMe,
} from '#lib/api/index.js';
import { status } from '#lib/http.js';
import { m } from '#lib/paraglide/messages.js';
import { deleteAccountSchema, editUserData, editUserFormId, editUserSchema } from '#lib/schemas/user.js';
import { apiClient, call } from '#lib/server/api.js';
import { apiFormError } from '#lib/server/form.js';
import { problemMessage } from '#lib/server/problem.js';
import { currentSessionId, deleteSession, listSessions, revokeSession } from '#lib/server/session.js';
import { isAdminUser } from '#lib/types/user.js';

import type { Actions, PageServerLoad } from './$types';

function userId(event: RequestEvent) {
  const id = Number(event.params.id);
  if (!Number.isInteger(id)) error(status.NOT_FOUND, 'User not found');
  return id;
}

export const load: PageServerLoad = async (event) => {
  const { user } = event.locals;
  if (!user) redirect(status.SEE_OTHER, '/login');
  const id = userId(event);

  // Admins see everyone's full details (banned and hidden users too), others their own; anyone else's is the public
  // view, which hides banned and hidden users.
  const client = apiClient(event);
  const params = { path: { id: String(id) } };
  const {
    data,
    error: apiError,
    response,
  } = user.role === 'ADMIN'
    ? await call(getAdminUser({ client, ...params }))
    : id === user.id
      ? await call(getMe({ client }))
      : await call(getUser({ client, ...params }));
  if (apiError) {
    if (response.status === status.UNAUTHORIZED) redirect(status.SEE_OTHER, '/login');
    error(response.status, problemMessage(apiError));
  }

  // The full view comes exactly when the viewer may edit: their own profile, or any as an admin.
  const editForm = isAdminUser(data)
    ? await superValidate(editUserData(data), zod4(editUserSchema), { id: editUserFormId(id) })
    : undefined;

  // On your own profile, or any as an admin.
  const self = id === user.id;
  const submissions =
    user.role === 'ADMIN'
      ? await call(listUserSubmissions({ client, ...params }))
      : self
        ? await call(listMySubmissions({ client }))
        : undefined;
  if (submissions?.error) error(submissions.response.status, problemMessage(submissions.error));
  const deleteForm = self ? await superValidate(zod4(deleteAccountSchema), { id: 'delete-account' }) : undefined;
  // Only your own: the store doesn't know who may see whose devices beyond that.
  const sessions = self ? await listSessions(user.id, event.cookies) : undefined;
  return {
    profile: data,
    editForm,
    deleteForm,
    admin: user.role === 'ADMIN',
    self,
    submissions: submissions?.data,
    sessions,
  };
};

export const actions: Actions = {
  update: async (event) => {
    const { user } = event.locals;
    if (!user) redirect(status.SEE_OTHER, '/login');
    const id = userId(event);
    const admin = user.role === 'ADMIN';
    const self = id === user.id;
    if (!admin && !self) error(status.FORBIDDEN, 'You can only edit your own profile');

    const form = await superValidate(event, zod4(editUserSchema));
    if (!form.valid) return fail(status.BAD_REQUEST, { form });
    const { username, email, role, isVerified, isHidden, isBanned, etag } = form.data;
    // Empty means none: null clears the field.
    const profile = { username, email, country: form.data.country || null, website: form.data.website || null };

    // Only the fields the form shows change (JSON Merge Patch); the api keeps the rest as they are. A 412 (changed
    // since the form was filled) comes back as the form's message.
    const client = apiClient(event);
    const ifMatch = etag ? { 'If-Match': etag } : undefined;
    const { error: apiError, response } = admin
      ? await call(
          patchUser({
            client,
            path: { id: String(id) },
            headers: ifMatch,
            // The api refuses an admin's own demotion or ban; the dialog disables those fields for them.
            body: { ...profile, role, isBanned, isVerified, isHidden },
          }),
        )
      : await call(patchMe({ client, headers: ifMatch, body: profile }));
    if (apiError) return apiFormError(form, response, apiError, 'Updating user');
    return { form };
  },

  revokeSession: async (event) => {
    const { user } = event.locals;
    if (!user) redirect(status.SEE_OTHER, '/login');
    if (userId(event) !== user.id) error(status.FORBIDDEN, 'You can only log out your own sessions');

    const id = (await event.request.formData()).get('id');
    // revokeSession only ends a session of this user, so another user's id can't log them out.
    if (typeof id !== 'string' || !(await revokeSession(user.id, id))) {
      return fail(status.NOT_FOUND, { message: m.sessions_not_found() });
    }
    if (id === (await currentSessionId(event.cookies))) {
      await deleteSession(event.cookies);
      redirect(status.SEE_OTHER, '/login');
    }
    return {};
  },

  deleteAccount: async (event) => {
    const { user } = event.locals;
    if (!user) redirect(status.SEE_OTHER, '/login');
    // Only your own account: deleteMe has no id.
    if (userId(event) !== user.id) error(status.FORBIDDEN, 'You can only delete your own account');

    const form = await superValidate(event, zod4(deleteAccountSchema));
    if (!form.valid) return fail(status.BAD_REQUEST, { form: { ...form, data: { password: '' } } });

    const { error: apiError, response } = await call(
      deleteMe({ client: apiClient(event), body: { password: form.data.password } }),
    );
    // Never send the password back.
    form.data.password = '';
    if (response.ok) {
      await deleteSession(event.cookies);
      redirect(status.SEE_OTHER, '/');
    }
    if (response.status === status.FORBIDDEN) return setError(form, 'password', m.account_delete_wrong_password());
    // E.g. 409 for the last admin, or an owner of a team: the api's detail shows as the form's message.
    return apiFormError(form, response, apiError, 'Deleting account');
  },
};
