import { moduleMetadata, type Meta, type StoryObj } from '@storybook/angular';
import { Dialog } from './dialog';

const meta: Meta = {
  title: 'Design system/Dialog',
  decorators: [moduleMetadata({ imports: [Dialog] })],
  args: { title: 'Remove project', open: true, size: 'small' },
  render: (args) => ({ props: args, template: `<ds-dialog [title]="title" [(open)]="open" [size]="size"><p>This cannot be undone.</p></ds-dialog>` }),
};

export default meta;
type Story = StoryObj;

export const Small: Story = { args: {} };
export const Large: Story = { args: { size: 'large' } };
