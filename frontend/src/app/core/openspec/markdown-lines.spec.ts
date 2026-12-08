import { atxHeading, fenceDelimiter, headingLabel, listItem, withoutClosingHashes } from './markdown-lines';

describe('markdown-lines', () => {
  it('reads fence delimiters', () => {
    expect(fenceDelimiter('  ```ts')).toEqual({ marker: '`', length: 3, rest: 'ts' });
    expect(fenceDelimiter('~~~~')).toEqual({ marker: '~', length: 4, rest: '' });
    expect(fenceDelimiter('    ```')).toBeNull();
    expect(fenceDelimiter('``')).toBeNull();
  });

  it('reads headings and labels', () => {
    expect(atxHeading('### Requirement: x  ')).toEqual({ level: 3, text: 'Requirement: x' });
    expect(atxHeading('###x')).toBeNull();
    expect(atxHeading('####### x')).toBeNull();
    expect(headingLabel('### requirement:   Foo ', 'Requirement', 3)).toBe('Foo');
    expect(headingLabel('## Requirement: Foo', 'Requirement', 3)).toBeUndefined();
    expect(headingLabel('#### Scenario: Bar', 'Scenario')).toBe('Bar');
  });

  it('strips closing hashes', () => {
    expect(withoutClosingHashes('Title ##')).toBe('Title');
    expect(withoutClosingHashes('###')).toBe('###');
  });

  it('reads list items', () => {
    expect(listItem('- a b')).toEqual({ ordered: false, text: 'a b' });
    expect(listItem('12) x')).toEqual({ ordered: true, text: 'x' });
    expect(listItem('-a')).toBeNull();
    expect(listItem('1.x')).toBeNull();
  });
});
