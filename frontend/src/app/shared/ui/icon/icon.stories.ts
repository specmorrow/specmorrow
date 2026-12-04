import { moduleMetadata, type Meta, type StoryObj } from '@storybook/angular';
import { Icon } from './icon';

const meta: Meta = {
  title: 'Design system/Icon',
  decorators: [moduleMetadata({ imports: [Icon] })],
  args: { name: 'specs' },
  render: (args) => ({ props: args, template: `<ds-icon [name]="name" />` }),
};

export default meta;
type Story = StoryObj;

export const Specs: Story = { args: {} };
export const Changes: Story = { args: { name: 'changes' } };
export const Person: Story = { args: { name: 'person' } };
export const Mention: Story = { args: { name: 'mention' } };
