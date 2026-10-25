import { moduleMetadata, type Meta, type StoryObj } from '@storybook/angular';
import { Skeleton } from './skeleton';

const meta: Meta = {
  title: 'Design system/Skeleton',
  decorators: [moduleMetadata({ imports: [Skeleton] })],
  args: { lines: 3, width: null },
  render: (args) => ({ props: args, template: `<ds-skeleton [lines]="lines" [width]="width" />` }),
};

export default meta;
type Story = StoryObj;

export const Default: Story = { args: {} };
export const Narrow: Story = { args: { lines: 1, width: '40%' } };
