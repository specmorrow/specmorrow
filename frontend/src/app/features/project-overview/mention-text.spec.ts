import { describe, expect, it } from 'vitest';
import { adjustMentions, mentionParts, mentionRequests, typedMention } from './mention-text';

const ada = { subject: 's-ada', username: 'ada', start: 3, end: 7 };

describe('SP-C-0015 mention text', () => {
  it('Edit a selected mention: text before it shifts the span, editing or extending the token drops it', () => {
    expect(adjustMentions('Hi @ada', 'Oh hi @ada', [ada])).toEqual([{ ...ada, start: 6, end: 10 }]);
    expect(adjustMentions('Hi @ada', 'Hi @ad', [ada])).toEqual([]);
    expect(adjustMentions('Hi @ada', 'Hi @adam', [ada])).toEqual([]);
    expect(adjustMentions('Hi @ada', 'Hi @ada!', [ada])).toEqual([ada]);
    expect(adjustMentions('Hi @ada', '', [ada])).toEqual([]);
  });

  it('Submit a message: offsets are relative to the trimmed text the server saves', () => {
    expect(mentionRequests('  Hi @ada ', [{ ...ada, start: 5, end: 9 }])).toEqual([{ subject: 's-ada', start: 3, end: 7 }]);
    expect(mentionRequests('Hi @Ada', [ada])).toEqual([]);
  });

  it('Type a prefix: only an @ at the start or after whitespace starts a lookup', () => {
    expect(typedMention('Hi @ad', 6)).toEqual({ start: 3, prefix: 'ad' });
    expect(typedMention('mail@ad', 7)).toBeNull();
    expect(typedMention('Hi @', 4)).toBeNull();
    expect(typedMention('Hi @ad more', 11)).toBeNull();
  });

  it('View a message containing markup: parts keep the text as plain strings around the mention', () => {
    const mention = { subject: 's-ada', username: 'ada', displayName: 'Ada', start: 15, end: 19 };
    expect(mentionParts('<script>x</script>', undefined)).toEqual([{ text: '<script>x</script>' }]);
    expect(mentionParts('<b>bold</b> cc @ada.', [mention])).toEqual([{ text: '<b>bold</b> cc ' }, { text: '@ada', mention }, { text: '.' }]);
  });
});
