import type { MentionRequest, MessageMentionDto } from '@core/api/generated';

/** A person chosen from the suggestions, at their @username in the draft (SP-C-0015). */
export interface DraftMention { subject: string; username: string; start: number; end: number; }

/** What a message form submits: the text and the people it mentions. */
export interface MessageDraft { body: string; mentions: MentionRequest[]; }

const usernameChar = /[\p{L}\p{N}._@+-]/u;

/**
 * Moves mentions after an edit from {@code before} to {@code after}; a mention the edit touches, or whose
 * text no longer reads @username on its own, is dropped so no stale recipient is notified.
 */
export function adjustMentions(before: string, after: string, mentions: readonly DraftMention[]): DraftMention[] {
  let prefix = 0;
  while (prefix < before.length && prefix < after.length && before[prefix] === after[prefix]) prefix++;
  let suffix = 0;
  while (suffix < before.length - prefix && suffix < after.length - prefix && before[before.length - 1 - suffix] === after[after.length - 1 - suffix]) suffix++;
  const shift = after.length - before.length;
  return mentions.flatMap(mention => {
    const moved = mention.end <= prefix ? mention : mention.start >= before.length - suffix ? { ...mention, start: mention.start + shift, end: mention.end + shift } : null;
    return moved && intact(after, moved) ? [moved] : [];
  });
}

/** The mentions as the API expects them: offsets in the trimmed text the server saves. */
export function mentionRequests(value: string, mentions: readonly DraftMention[]): MentionRequest[] {
  const lead = value.length - value.trimStart().length, length = value.trim().length;
  return mentions.filter(mention => intact(value, mention) && mention.start >= lead && mention.end - lead <= length)
    .map(mention => ({ subject: mention.subject, start: mention.start - lead, end: mention.end - lead }));
}

/** The @prefix being typed just before {@code caret}, or null when the caret is not in one. */
export function typedMention(value: string, caret: number): { start: number; prefix: string } | null {
  const match = /(?:^|\s)@([\p{L}\p{N}._+-]{1,255})$/u.exec(value.slice(0, caret));
  return match ? { start: caret - match[1].length - 1, prefix: match[1] } : null;
}

/** Splits saved text into plain and mentioned parts for inert rendering. */
export function mentionParts(body: string, mentions: readonly MessageMentionDto[] | undefined): { text: string; mention?: MessageMentionDto }[] {
  const parts: { text: string; mention?: MessageMentionDto }[] = [];
  let at = 0;
  for (const mention of [...(mentions ?? [])].sort((a, b) => a.start - b.start)) {
    if (mention.start < at || mention.end > body.length) continue;
    if (mention.start > at) parts.push({ text: body.slice(at, mention.start) });
    parts.push({ text: body.slice(mention.start, mention.end), mention });
    at = mention.end;
  }
  if (at < body.length || !parts.length) parts.push({ text: body.slice(at) });
  return parts;
}

function intact(value: string, mention: DraftMention): boolean {
  return value.slice(mention.start, mention.end) === `@${mention.username}` && !usernameChar.test(value.charAt(mention.end));
}
