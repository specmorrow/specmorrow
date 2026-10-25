import { inject, Injectable, signal } from '@angular/core';
import { CommentApi, Configuration, type MentionRecipientCollectionDto } from '@core/api/generated';
import { AuthenticationService } from '@core/auth/authentication';

/** Searches the open project's members for @mentions; provided by the project overview (SP-C-0013). */
@Injectable()
export class MentionDirectory {
  readonly projectRef = signal('');
  private readonly auth = inject(AuthenticationService);
  private readonly api = new CommentApi(new Configuration({ basePath: window.location.origin, accessToken: () => this.auth.user()?.access_token ?? '' }));

  search(prefix: string): Promise<MentionRecipientCollectionDto> {
    return this.api.searchProjectMentionRecipients({ ref: this.projectRef(), searchMentionRecipientsRequest: { prefix } });
  }
}
