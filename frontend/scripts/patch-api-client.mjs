// Post-generation fixes for the typescript-fetch client in src/app/core/api/generated (`npm run generate-api`).
import { readFileSync, writeFileSync } from 'node:fs';

const root = new URL('../src/app/core/api/generated/', import.meta.url);

function patch(file, from, to) {
  const url = new URL(file, root);
  const text = readFileSync(url, 'utf8');
  if (!text.includes(from)) {
    throw new Error(`Recheck the ${file} patch against the updated generator: "${from}" not found`);
  }
  writeFileSync(url, text.replace(from, to));
}

// The generated FetchError redeclares Error.cause, which tsconfig's noImplicitOverride rejects.
patch('runtime.ts', 'constructor(public cause: Error', 'constructor(public override cause: Error');
// shortcut: typescript-fetch nests exploded object filters; remove when upstream flattens them, see openspec/specs/service-openapi-contract/spec.md.
patch(
  'apis/OpenSpecPullRequestApi.ts',
  "queryParameters['filter'] = requestParameters['filter'];",
  "Object.assign(queryParameters, requestParameters['filter']);",
);
