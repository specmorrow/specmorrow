import { moduleMetadata, type Meta, type StoryObj } from '@storybook/angular';
import { Badge } from './badge';

const meta: Meta = {
  title: 'Design system/Badge',
  decorators: [moduleMetadata({ imports: [Badge] })],
  args: { variant: 'neutral' },
  render: (args) => ({ props: args, template: `<ds-badge [variant]="variant">Label</ds-badge>` }),
};

export default meta;
type Story = StoryObj;

export const Neutral: Story = { args: {} };
export const Added: Story = { args: { variant: 'added' } };
export const Modified: Story = { args: { variant: 'modified' } };
export const Removed: Story = { args: { variant: 'removed' } };
export const Count: Story = { args: { variant: 'count' } };
