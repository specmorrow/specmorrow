import { describe, expect, it } from 'vitest';
import { specDocument } from './spec-markdown';

describe('specDocument scenarios', () => {
  it('recognizes fenced requirement identifiers', () => {
    expect(specDocument('### Requirement: `SP-P-0001` A rule').requirements[0]).toMatchObject({ id: 'SP-P-0001', title: 'A rule' });
  });

  it('recognizes identifiers of any prefix and leaves headings without one', () => {
    const titles = ['`PB-PC-0007` A premium is pro-rated', 'CM-C-0013 Claim resubmission', 'SP-RV-0007 A review', 'A rule without ID']
      .map(heading => specDocument(`### Requirement: ${heading}`).requirements[0]);
    expect(titles.map(item => [item.id, item.title])).toEqual([
      ['PB-PC-0007', 'A premium is pro-rated'], ['CM-C-0013', 'Claim resubmission'], ['SP-RV-0007', 'A review'], ['', 'A rule without ID'],
    ]);
  });

  it('renders GIVEN and AND as scenario labels like WHEN and THEN', () => {
    const spec = specDocument('### Requirement: A rule\n\n#### Scenario: Works\n\n- **GIVEN** a policy\n- **AND** a life\n- **WHEN** priced\n- **THEN** charged');
    expect(spec.requirements[0].scenarios[0].blocks.map(block => block.html)).toEqual([
      '<p><strong class="scenario-label">GIVEN</strong> a policy</p>', '<p><strong class="scenario-label">AND</strong> a life</p>',
      '<p><strong class="scenario-label">WHEN</strong> priced</p>', '<p><strong class="scenario-label">THEN</strong> charged</p>',
    ]);
  });

  it('renders WHEN and THEN as scenario labels and omits the repeated document title', () => {
    const spec = specDocument('# Product specification\n\n### Requirement: A rule\n\n#### Scenario: Works\n\n- **WHEN** a thing happens\n- **THEN** it works');

    expect(spec.introduction).toEqual([]);
    expect(spec.requirements[0].scenarios[0].blocks.map(block => block.html)).toEqual([
      '<p><strong class="scenario-label">WHEN</strong> a thing happens</p>',
      '<p><strong class="scenario-label">THEN</strong> it works</p>',
    ]);
  });
});
