import { moduleMetadata, type Meta, type StoryObj } from '@storybook/angular';
import { DsInput } from './text-field';

const meta: Meta = {
  title: 'Design system/Text field',
  decorators: [moduleMetadata({ imports: [DsInput] })],
  args: {},
  render: (args) => ({ props: args, template: `<label for="name">Name</label> <input dsInput id="name" placeholder="Jane Doe" />` }),
};

export default meta;
type Story = StoryObj;

export const Default: Story = { args: {} };
