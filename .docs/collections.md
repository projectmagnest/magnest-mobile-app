# Collections

Part 1 is for everyone, Part 2 for QA, Part 3 for developers. Nothing here is aspirational: it describes the shipped behaviour and is
updated with the code.

## Part 1 — for everyone

| Always true | |
|---|---|
| The web app's order | Unsorted first, then the collection with the newest addition |
| One entry | Name, number of images, up to four of the newest images |
| Unsorted | Every image that is in no collection. It is always there, also when it is empty |
| The list is there without a server | The first 100 collections stay on the phone, as they were the last time the server answered. Signing out, or another user, removes them |

## Part 2 — for QA

| Constant | Value | Where |
|---|---|---|
| Collections loaded at once | 100 | `CollectionsBindings` |
| Collections kept on the phone | 100, and Unsorted | `CollectionsKeeper` |

| # | Situation | Expected result | Pinned by |
|---|---|---|---|
| 1 | No collection yet | Unsorted, and a hint how to create one | `CollectionsViewModelTest` |
| 2 | Without a connection | The kept list. Previews that were never seen show a quiet placeholder | `CollectionsViewModelTest` |
| 3 | Nothing kept, no connection | "Your collections could not be loaded" with "Try again"; it goes on by itself when the server answers | `CollectionsViewModelTest` |
| 4 | The phone lacks the permission | The message says so; the user stays signed in | `CollectionsViewModelTest` |
| 5 | "Sign out", or another user | The list is removed from the phone | `DefaultCollectionsInteractorTest` |
| 6 | The session ends by itself | The list stays | `DefaultCollectionsInteractorTest` |

## Part 3 — for developers

1. `ApiCollectionLists` asks for the collections, the counts and the newest images of Unsorted at the same time. The first page is complete
   or fails as a whole.
2. `CollectionsViewModel` shows `kept(owner)` first; the server's first page replaces it.
3. `CollectionsKeeper` writes every first page and deletes what belongs to another owner, from app start.

| Area | Test class |
|---|---|
| Requests and refusals | `ApiCollectionListsTest` |
| Screen states | `CollectionsViewModelTest` |
| What stays and what is deleted | `DefaultCollectionsInteractorTest` |
