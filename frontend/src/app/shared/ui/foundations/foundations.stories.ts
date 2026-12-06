import type { Meta, StoryObj } from '@storybook/angular';

const colors = [
  ['Canvas', '--ds-color-canvas'], ['Surface', '--ds-color-surface'], ['Text', '--ds-color-text'],
  ['Muted', '--ds-color-muted'], ['Border', '--ds-color-border'], ['Brand', '--ds-color-brand'],
  ['Brand soft', '--ds-color-brand-soft'], ['Success', '--ds-color-success'],
  ['Success soft', '--ds-color-success-soft'], ['Danger', '--ds-color-danger'], ['Focus', '--ds-color-focus'],
];

const meta: Meta = { title: 'Design system/Foundations' };

export default meta;
type Story = StoryObj;

export const Colors: Story = {
  render: () => ({
    template: `<div style="display:grid;grid-template-columns:repeat(4,1fr);gap:var(--ds-space-3)">${colors
      .map(([name, token]) => `<div><span style="display:block;height:72px;border:1px solid var(--ds-color-border);border-radius:var(--ds-radius-sm);background:var(${token})"></span><strong>${name}</strong><br><code>${token}</code></div>`)
      .join('')}</div>`,
  }),
};

export const TextUtilities: Story = {
  render: () => ({
    template: `<p class="ds-eyebrow">Requirement comparison</p><p>Proposed text <span aria-hidden="true">+</span><span class="ds-visually-hidden">Added: </span>review the scenarios.</p>`,
  }),
};
