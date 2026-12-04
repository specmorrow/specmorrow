## 1. Backend

- [x] 1.1 Add `MY_CHANGE` to `ReviewMentionDto.reason` and regenerate the OpenAPI output
- [x] 1.2 Add `ReviewMentionRepository.findReadableRequestsOnChanges` and merge it into `ReviewMentionQueryService.list` with the precedence of `SP-RV-0056`
- [x] 1.3 Endpoint-test `Change request on my change`, `Requester reassigned or cleared`, `Message with several reasons` and `Discussions and baseline requests` in `ListMyReviewMentionsTest`

## 2. Frontend

- [x] 2.1 Label `MY_CHANGE` entries "<reviewer> requested a change on your change" and add the "On my changes" filter tab
- [x] 2.2 Test the label and filter in `my-reviews-page.spec.ts`

## 3. Verification

- [x] 3.1 Run `openspec validate`, `./gradlew check`, `./gradlew integrationTest`, `npm test` and `npm run build`
- [ ] 3.2 Browser-check My reviews as a change requester
