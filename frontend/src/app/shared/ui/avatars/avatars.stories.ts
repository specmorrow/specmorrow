import { moduleMetadata, type Meta, type StoryObj } from '@storybook/angular';
import { Avatars } from './avatars';

const meta: Meta = {
  title: 'Design system/Avatars',
  decorators: [moduleMetadata({ imports: [Avatars] })],
  args: { names: ['Jane Doe', 'Sam Lee'], max: 3, size: 'md' },
  render: (args) => ({ props: args, template: `<ds-avatars [names]="names" [max]="max" [size]="size" />` }),
};

export default meta;
type Story = StoryObj;

export const Default: Story = { args: {} };
export const Overflow: Story = { args: { names: ['Jane Doe', 'Sam Lee', 'Ann Bo', 'Cy Dee', 'Ed Fox'] } };
export const Small: Story = { args: { size: 'sm' } };
