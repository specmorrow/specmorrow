import { describe, expect, it } from 'vitest';
import { Configuration, OpenSpecPullRequestApi } from '@core/api/generated';

describe('PR collection generated client', () => {
  it('serializes the typed form-exploded filter as flat query parameters', async () => {
    let requested: URL | undefined;
    const api = new OpenSpecPullRequestApi(new Configuration({
      basePath: 'https://specmorrow.example',
      fetchApi: async input => {
        requested = new URL(String(input));
        return new Response(JSON.stringify({ available: true, pullRequests: [] }), { status: 200, headers: { 'Content-Type': 'application/json' } });
      },
    }));
    await api.listOpenSpecChangePullRequests({ ref: 'project-a', filter: { includeHistory: true, pullRequest: 42, headSha: 'a'.repeat(40), sourceRepository: 1234 } });
    expect(requested?.searchParams.get('includeHistory')).toBe('true');
    expect(requested?.searchParams.get('pullRequest')).toBe('42');
    expect(requested?.searchParams.get('headSha')).toBe('a'.repeat(40));
    expect(requested?.searchParams.get('sourceRepository')).toBe('1234');
    expect(requested?.search).not.toContain('filter');
  });
});
