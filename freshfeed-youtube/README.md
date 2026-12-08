# FreshFeed YouTube

This independent project searches live YouTube results only. No bundled video catalog is loaded.
The sibling `../FreshFeed` offline project is unchanged.

## IntelliJ setup

1. Open this **freshfeed-youtube** folder as a **New Window** in IntelliJ (not as a module in the offline project).
2. Select JDK 25, mark `src` as Sources Root and add `lib/flatlaf-3.7.jar` as a module library.
3. Run **FreshFeedApp** with this project root as working directory.
4. Enable **YouTube Data API v3** in your Google Cloud project and create an API key for that project.
   Restrict the key to YouTube Data API v3. See Google's
   [setup instructions](https://developers.google.com/youtube/v3/getting-started).
5. Set **YOUTUBE_API_KEY** in your operating-system environment before launching IntelliJ. Restart
   IntelliJ after changing it so the Java process inherits the environment. Do not paste the key
   into Java source, VM arguments, shared run configurations, versioned files or logs.
   A shell-local environment variable only reaches programs launched from that shell.

The app reads the environment variable only when a search is submitted. It sends the key in the
`X-Goog-Api-Key` HTTPS header to `www.googleapis.com`; it is not embedded in URLs or saved by the app.
Google documents [API-key headers](https://cloud.google.com/docs/authentication/api-keys-use).
No key is bundled. You do not need OAuth for this public-video search milestone.

## Demo and available features

Run **FreshFeedApp** from this project. Home → Search YouTube →
enter **easy cake recipe** → Enter or Search YouTube. Results show titles, channels, thumbnails,
and ordinary YouTube links. Load more requests the next page when available.
Typing, opening the screen, and switching profiles do not send API requests. Requests run in
background workers with timeouts and stale-response protection. Authentication, error handling,
and pagination are unchanged. Selecting/opening a live result never records a watch.

Caption import, caption search, and imported-caption timestamp links have been removed. Existing user files under `data-youtube/captions/`, if present, are preserved but are no longer loaded. Ordinary YouTube source links remain available.
Local catalog search, transcript details, hidden-repost previews are no longer available. Local comparison now ranks fetched YouTube candidates as described below. Browse by topic supplies editorial query shortcuts, not a local video catalog. Home now contains the live FreshFeed Picks feature described below.

Existing profiles, saved history, clear-history action, history settings and theme preferences
are preserved. Saved data stays at `<this project>/data-youtube/freshfeed.properties`.
No reset, migration, or merge with offline history is performed.

## Build and checks

```powershell
.\build.ps1 build
.\build.ps1 checks
.\build.ps1 run
```

Before removal, all existing suites passed. After removal, RecommendationChecks (including
SearchChecks), DashboardChecks and YouTubeChecks remain runnable. They cover the unchanged
history/persistence and algorithm behavior using small test-only fixtures, plus API parsing,
pagination, errors, submit-only requests, stale responses, regular source links.
Test fixtures are never loaded by the application and do not provide mock live results or captions.
CatalogChecks and OfflineChecks were removed because they require the deleted bundled catalogs.
No authenticated API requests are made by checks; live results still require manual testing with
your environment key. The API client itself is unchanged.

Removed: real JSON catalog and category metadata/attribution, sample catalog, catalog loaders,
import tool, catalog-dependent checks, outdated offline guide, and generated build output
(rebuilt by the command above). The reusable recommendation/category/search engine classes
remain solely for their unchanged algorithms and regression checks, not application catalog search.

## FreshFeed live watch history

Select a live result and click **Mark as watched** above its details. Only this action records a
watch; selecting a result or opening its YouTube link never does. This is FreshFeed history,
not synchronization with your YouTube account.

Open **Watch history** to see title, channel and watch time (your computer's time zone), oldest
watch first. Annie, Mel and Rasna have independent histories. A repeat watch of the same YouTube
ID updates its time and moves it to the end. Entries stay until **Clear history** clears that
profile. Earlier legacy history, if any, is retained as titles; missing metadata is not invented.

In **Settings**, enable **Hide watched videos from YouTube search results**. This saved option
uses the active profile's history and filters fetched pages without spending API quota. Switching
profiles, clearing history or disabling the option refreshes cached results. **Load more** remains
available when the API has another page, including when all fetched results are hidden. No automatic
extra pages are requested. The setting is shared; membership is per profile.

History uses the existing atomic UTF-8 properties file at
`<freshfeed-youtube>/data-youtube/freshfeed.properties`, with video ID, title, channel and watch time.
No offline files or API credentials are copied into it. Old settings files load without a reset;
the earlier offline-style history-size limit does not truncate live history.

Try: select Annie → Search YouTube → `easy cake recipe` → select a result → Mark as watched →
Watch history → enable Hide watched in Settings → return to search → switch to Mel. Restart to
check persistence. Run `build.ps1 checks` for offline regression and deterministic live-history/API
checks; authenticated live API/browser behavior still requires manual testing with your key.

## FreshFeed Picks

**Not interested** hides the exact YouTube video ID for this profile. Picks refill from
the last Refresh response. **Clear dismissed choices** restores eligibility from the same
candidates. Both actions save locally and make zero API requests. The fixture compares
the same candidates with and without a dismissal. User ratings would be needed to measure
whether people prefer the changed list.

On Home, **FreshFeed Picks** uses the selected profile's existing live watch history.
These are **FreshFeed recommendations, not YouTube's personal feed**. With no history, the
section explains that videos must first be explicitly marked watched.

Click **Refresh** to fetch candidates. Each click makes at most three search requests (one page
of up to ten candidates each), using up to four meaningful words per title from the last five
watches. Common stop words, generic video words, short tokens and number-only tokens are excluded.
At most three distinct topic queries are used, newest first. This is a simple keyword heuristic,
without synonym or semantic understanding; titles with no usable words produce an explanation.

FreshFeed excludes all watched IDs for that profile and duplicate candidate IDs. It ranks titles
by exact token overlap with the selected topics, weighting newer topics more heavily. Zero-overlap
candidates are dropped. During selection, score is divided by one plus the number already selected
from that channel name (case-insensitive); ties use ascending video ID. Channel-name diversity is a
heuristic, not a guaranteed unique-channel rule. Up to five picks appear, each with the actual watched
title that contributed most to its score: **Related to [title]**.

Opening a pick on YouTube does not record a watch. **Mark as watched** uses the same explicit action
and persistent history as live search. A changed profile/history clears old picks and cancels stale
work; click Refresh again. Theme changes and navigation do not fetch. Picks stay in memory only,
and no local catalog, captions, timestamps, categories, automatic pagination or recommendations API
are added. Requests run off the Swing thread and reuse the existing safe API error handling.

Try Annie → Search YouTube → search `chocolate cake recipe` → mark a relevant result watched →
FreshFeed (Home) → FreshFeed Picks → **Refresh**. Switch to a profile without history to see the
empty-history guidance. All API calls use your existing environment key without logging it.

Validation: the existing check suites plus deterministic Picks checks cover keyword extraction,
watched/duplicate/unrelated exclusion, channel variety, real reason attribution, submit-only
requests and stale-profile suppression. No authenticated live requests are made by these checks;
actual API availability and result relevance still need manual verification with your key.

## Browse by topic and search suggestions

Home and the main navigation both offer **Browse by topic**. Ten FreshFeed topics each contain
four suggested queries, defined once in `FreshFeedTopics.java`. These are editorial shortcuts;
no video records, captions or API results are bundled. Browse works with empty watch history.
Selecting a topic makes no network request. Clicking one of its queries opens Search YouTube,
fills the editable input, and submits through the existing background search/pagination flow.

Typing in Search YouTube locally matches word starts within these phrases (case-insensitive),
showing up to five suggestions in alphabetical order. Try `net`: computer networks, network
security, network subnetting. **Down/Up** select, **Enter** searches the selection, and **Escape**
dismisses the dropdown. Enter without a selection submits your typed query. Click a suggestion
to search it, or click Search YouTube to submit the current input. Typing alone spends no quota.
Load more, Hide watched, profiles, themes, saved history and FreshFeed Picks remain in place.

IntelliJ: run **FreshFeedApp** with the **FreshFeed YouTube** configuration. On Home choose Browse
by topic → Food & Cooking → quick dinner recipes. Edit the resulting query or use Load more.
Then type `net`, press Down and Enter. Only submitted searches or explicit Picks Refresh request
videos; topic selection and suggestion lookup are local. All video results come from YouTube.

Checks: `build.ps1 checks` includes headless Swing fixture checks for all topic choices, Browse
query routing, editable inputs, mouse selection, Down/Up/Enter/Escape handlers, and zero API calls
on typing or opening/selecting Browse. These use injected responses, not authenticated YouTube.
Native popup focus/placement and real results remain manual desktop checks; no API key is printed.

## Algorithm comparison over loaded YouTube candidates

Search YouTube, then open **Algorithm comparison**. The two tables compare the same unique
video IDs loaded so far, not all of YouTube. Search itself retains YouTube order and its existing
Hide watched behavior. Comparison ranks locally; opening the view, inspecting possible reposts,
and restoring candidates make zero API calls. Load more and profile/filter/history changes
recompute the comparison. A new submitted query resets restoration overrides.

The existing API search now also requests its snippet description. Older/missing descriptions
are empty. No separate metadata or caption request is added. Relevance uses the existing
lowercasing, stop-word filtering and prefix-token matching: each distinct query term contributes
+3 if present in the title and +1 if present in the description, at most once in each field.
Scores descend, with ascending YouTube ID as the stable tie-break. Zero-score fetched results
remain visible in relevance order rather than being represented as positive keyword matches.

FreshFeed first applies the active profile's Hide watched setting, then flags **Possible reposts**:
at least five distinct retained terms in each title, Jaccard title-term overlap >=90%, and exactly
matching numeric-containing tokens. This is a conservative title heuristic, not proof of duplicated
content. Among eligible candidates, the higher score wins (lower ID on ties). Flagged rows show
both titles, channels, IDs, scores and the reason. **Restore hidden candidate** restores it to the
FreshFeed comparison for this search, without bypassing Hide watched or changing saved history.
The rows remain available in ordinary YouTube Search. No real content-group annotation is invented.

FreshFeed next favors less-used channel names only among equal relevance scores, retaining ID
tie-breaks. Thus channel diversity cannot lift a weaker score over a stronger one. Channel names
are case-insensitive proxies, not guaranteed unique channel IDs. The view shows both orders,
rank changes, promotion/filter explanations and distinct channel counts in each top ten.

### Actual complexity

Let N be unique loaded videos, R the total incoming records, Q distinct query terms, U the maximum
number of title/description tokens per record, and C the total text length processed. Expected hash
lookup costs are used. This implementation recomputes on changes; it is intended for loaded pages.

| Stage | Time | Extra space |
|---|---|---|
| Exact-ID deduplication | O(R) expected | O(N) |
| Tokenization and scoring | O(C + N Q U) | O(N U + Q) including retained title sets |
| Initial relevance sort | O(N log N) | O(N) |
| Possible-repost detection | O(N² U) worst case: pairwise title-set comparisons | O(U) temporary per pair; O(N) decisions |
| Equal-score channel diversification and reason/rank tracking | O(N²) with straightforward repeated scans | O(N) |
| Tables, top-ten counts, restore recomputation | O(N) display; restore repeats ranking above | O(N) table rows |

Input strings remain shared; comparison snapshots and ranking/table models add references and
metadata, not another video catalog. No timings or RAM estimates are claimed. The pairwise cost
can become noticeable if many pages are loaded; comparisons currently run locally on Swing's
thread, while all existing API requests remain background tasks.

Demo: run **FreshFeedApp**, search `Java hash tables tutorial`, Load more if desired, then Algorithm
comparison. Mark a result watched in Search and enable Hide watched to inspect filtering. If a
possible repost is flagged, Inspect possible reposts → Restore hidden candidate. Real searches
may contain no flagged pair; the fixed check fixture deliberately covers one.

Verification: the fixed fixture includes a watched result, repeated ID, possible repost with unequal
scores, several equally relevant results from one channel, a second channel, and a weak description
match. Checks cover restoration, distinct channels, rank reasons, stable ties, numeric-title guards,
and comparison updates through the existing no-extra-request UI fixtures. All use injected data;
no authenticated live API comparison or manual desktop verification is claimed.

