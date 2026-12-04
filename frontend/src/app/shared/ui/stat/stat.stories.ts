import { moduleMetadata, type Meta, type StoryObj } from '@storybook/angular';
import { Stat, Stats } from './stat';

const meta: Meta = {
  title: 'Design system/Stat',
  decorators: [moduleMetadata({ imports: [Stat, Stats] })],
  args: { label: 'Requirements', value: 42, detail: '3 changed', tone: undefined, loading: false },
  render: (args) => ({ props: args, template: `<ds-stats aria-label="Totals"><ds-stat [label]="label" [value]="value" [detail]="detail" [tone]="tone" [loading]="loading" /></ds-stats>` }),
};

export default meta;
type Story = StoryObj;

export const Default: Story = { args: {} };
export const Added: Story = { args: { tone: 'added' } };
export const Loading: Story = { args: { loading: true } };
