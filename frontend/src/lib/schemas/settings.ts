import type { UiSchemaRoot } from '@sjsf/form';
import type { SchemaDefinition } from '@sjsf/form/core';
import { adapt } from '@sjsf/zod4-validator/classic';
import { z } from 'zod';

import type { Settings } from '#lib/api/index.js';
import { m } from '#lib/paraglide/messages.js';
import { settingsJsonSchema } from '#lib/types/schemas.js';

/**
 * The settings form's schema, built from the api's own (types, limits, descriptions; see dto/Settings.kt), so a new
 * setting there shows up on the config page after `bun run gen:api`. Typed with the api's Settings type, which
 * fromJSONSchema can't infer (the pipe adds the type and keeps the schema's limits).
 */
// The cast only drops `as const`'s readonly: nullable fields have `type: ['string', 'null']`, which zod wants mutable.
export const settingsSchema = z
  // oxlint-disable-next-line typescript/no-unsafe-type-assertion -- same object, only the readonly differs
  .fromJSONSchema(settingsJsonSchema as unknown as Parameters<typeof z.fromJSONSchema>[0])
  .pipe(z.custom<Settings>());

/**
 * The settings form's validator and schema, for the page and its action. zod writes a nullable setting as
 * `anyOf: [<type>, {type: 'null'}]`, which sjsf shows as a picker between the two ("option 1", "option 2"); merged
 * into `type: [<type>, 'null']` it's one plain field, and an emptied one is left out, which the api stores as null.
 * The property keeps its own `$id`, by which the validator finds its (nullable) zod schema.
 */
export function adaptSettings() {
  const adapted = adapt(settingsSchema);
  const properties = Object.fromEntries(
    Object.entries(adapted.schema.properties ?? {}).map(([key, property]) => [key, mergeNullable(property)]),
  );
  return { ...adapted, schema: { ...adapted.schema, properties } };
}

function mergeNullable(property: SchemaDefinition): SchemaDefinition {
  if (typeof property === 'boolean' || property.anyOf?.length !== 2) return property;
  const [value, nil] = property.anyOf;
  if (typeof value === 'boolean' || typeof nil === 'boolean' || nil.type !== 'null' || typeof value.type !== 'string') {
    return property;
  }
  const { anyOf: _anyOf, ...outer } = property;
  const { $id: _id, ...inner } = value;
  return { ...inner, ...outer, type: [value.type, 'null'] };
}

const messages: Record<string, unknown> = m;

/** The message [key] if there is one; looked up by name, so a missing one falls back instead of failing the build. */
function translate(key: string): string | undefined {
  const message = messages[key];
  return typeof message === 'function' ? String(message()) : undefined;
}

/** "maxTeamSize" → "Max team size": the label when there's no `settings_<key>` message yet. */
const humanize = (key: string) =>
  key
    .replace(/([A-Z])/g, ' $1')
    .replace(/^./, (c) => c.toUpperCase())
    .trim();

/** Widgets other than the type's default, by field. */
const components: Record<string, UiSchemaRoot> = {
  ctfDescription: { 'ui:components': { textWidget: 'textareaWidget' } },
  rules: { 'ui:components': { textWidget: 'textareaWidget' } },
};

/**
 * Labels and help texts in the current locale: `settings_<key>` and `settings_<key>_description` messages, falling
 * back to the key and the schema's (English) description. Call it where it renders, not at module level.
 */
export function settingsUiSchema(): UiSchemaRoot {
  return Object.fromEntries(
    Object.entries(settingsJsonSchema.properties).map(([key, property]) => [
      key,
      {
        ...components[key],
        'ui:options': {
          title: translate(`settings_${key}`) ?? humanize(key),
          description: translate(`settings_${key}_description`) ?? property.description,
        },
      },
    ]),
  );
}
