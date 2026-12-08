# FreshFeed — Offline v2

Transcript-Based Video Recommendation with Repetition Filtering and Watch-History Management.
Plain Java + Swing + FlatLaf. Search, suggestions, categories, recommendations and saved history
work offline. Only clicking a source link opens YouTube in your browser. No YouTube API, database,
ML model, automatic transcription or embedded playback is used.

## Open and run in IntelliJ

Open the project folder in IntelliJ with JDK 25, mark `src` as Sources Root and add
`lib/flatlaf-3.7.jar` as a module library. Run **FreshFeedApp** with the project root
as working directory. The default sample includes original demo transcripts and timestamps.

From PowerShell with the JDK on PATH or JAVA_HOME set:

```powershell
.\build.ps1 build
.\build.ps1 run
.\build.ps1 checks
```

The real catalog is local-only pending caption redistribution clearance. If you have an
authorized copy at `catalogs/real-videos.json`, use VM option `-Dfreshfeed.catalog=real`.
The recipe demos and the full catalog checks below require that file. Without it, run
`RecommendationChecks` and `DashboardChecks` for sample-independent checks.
See [dataset attribution](catalogs/ATTRIBUTION.md).

On Home, **Not interested** hides the entire content group from this profile's recommendations
and Explore. **Clear dismissed choices** restores eligibility. Search and watch history are
independent. Feedback is saved with preferences. The fixture compares the list before and
after dismissal on the same catalog; this measures filtering, not user-rated relevance.

## Primary demo: recipe

Use a profile with no relevant watches (Annie is selected on startup), and Title + transcript mode.
For an isolated demo without touching existing history, add `-Dfreshfeed.dataDir=out/demo-data`.

1. Home → **Start searching**. Type **rec**. The five catalog-backed suggestions are:
   **recipe**, **cake recipe**, **chicken recipe**, **delicious recipe**, **potato recipe**.
2. Click **recipe**. It fills the box and searches immediately. Arrow Up/Down and Enter also
   select a suggestion; Escape dismisses the dropdown. Enter with no highlighted suggestion,
   or the Search button, searches the text as typed.
3. With empty history, the scrollable list contains **all 63 eligible results**, not just ten.
4. Open **Category** → **Food & Cooking / Desserts & Baking (11)**, then
   **Food & Cooking / Meals & Snacks (33)**. Each uses the cached ranked results; no new search
   is needed. Both include videos beyond the former top-ten list.
5. Click FreshFeed → **Browse categories**. Choose the same tags without entering any query.
   Food & Cooking has **107** eligible videos: **24 Desserts & Baking**, **83 Meals & Snacks**.
6. **Mark as watched** explicitly records a watch and refreshes results, counts and Home.
   Merely selecting a result, selecting a category or opening a URL never records a watch.

Counts for `recipe`, Title + transcript, empty history:

| Category | Eligible videos |
| --- | ---: |
| All | 63 |
| Food & Cooking | 44 |
| Food & Cooking / Desserts & Baking | 11 |
| Food & Cooking / Meals & Snacks | 33 |
| Crafts & DIY | 3 |
| Learning & Study | 4 |
| Other topics | 7 |
| Science & Engineering | 1 |
| Sports & Fitness | 2 |
| Technology & Computing | 1 |
| Travel & Places | 2 |

Counts are after watched and known-repost filtering, across the complete eligible result set.
A video may have several tags, and a Food child also has the Food parent tag, so counts need not
sum to All. Filter choices only show categories with eligible matches. Query words can occur in
passing in transcripts: All preserves the engine's keyword results; tags help narrow the topic.

`net` is supported but is not our curated primary demo. Its actual suggestions are **network**,
**associate network**, **english netflix**, **entrepreneurship network**, and
**entrepreneurship network congress**. The app does not fabricate computer-network phrases when
those phrases are absent from the title catalog. Prefix lookup also works at phrase word boundaries.

## Search, browse and Home behavior

- Search and Browse have **no result cap**. All eligible videos are accessible by scrolling.
  Settings no longer has Results to show. The old `resultsLimit` property is retained solely for
  file-format compatibility and is ignored by these screens and Algorithm comparison.
- Search supports **Title only** and **Title + transcript**. A matching title needs no transcript.
- Lowercase Unicode words, ignore the stop words below, and score each distinct query term once:
  title +3, transcript +1, both +4. Prefix `hash` matches `hashing` and `hashmap`, not `crash` or
  `rehash`. Matching is word-prefix matching, without synonym understanding.
- Exclude watched groups first unless **Include recently watched videos** is enabled. Keep the
  highest-ranked upload in each explicit content group. The priority queue ranks by distinct
  matched terms descending, score descending, then video ID ascending.
- Categories filter this ranked eligible snapshot. A group is assigned the winning upload's tags.
  Selecting a category does not rescore, rerank or update history. A query/profile/history/mode or
  watched-setting change creates a fresh eligible snapshot and counts.
- Browse starts with every catalog record, uses the same watched/group filtering, and ranks by
  ascending video ID (all browse scores are zero). It uses exactly the same stored category tags.
  Typing and submitting a query leaves Browse and starts a normal search.
- The clickable repeated-upload count opens **Hidden reposts** with both titles, IDs, scores,
  transcript previews, shared group label and actual winner reason. For a category it shows
  pairs whose winning upload is in that category. Watched exclusions remain a search-wide count.
- FreshFeed returns Home and clears visible Search state; the top Search button reopens the current search without resubmitting it.
  Algorithm comparison retains the last submitted query, mode and selected search category and
  identifies them explicitly. Both algorithms compare all results in that category, including scores/order.
- Home independently shows up to **five** unwatched suggestions from meaningful words in recent
  watched titles using the existing index. It applies watched and known-repost filtering even if
  Search includes watched videos. With no usable history/candidates it labels its selection
  **Explore videos**. View video is read-only; Mark as watched is explicit. Profile/history/settings
  changes refresh Home. There is no semantic/ML personalization.
- Dark is the default; the Light/Dark dropdown changes the theme immediately without losing state.

Stop words, defined once in `Tokenizer.java`:
`a an the am is are was were be been being at by for from in into of on to with and or but how`.
An all-stop-word query returns no search results.

## Real catalog, tags and timestamps

The offline JSON contains **959 unique source videos and 189,339 complete timed caption segments**.
The previous 300 records retain all IDs, titles, URLs and caption text/times unchanged. Only category
metadata was added. New local IDs are appended and may have gaps. The importer selected toward
1,000 from all three dataset shards; it did not fill the remaining places with unsuitable rows.

Source: [arrmlet/data-universe-youtube-1](https://huggingface.co/datasets/arrmlet/data-universe-youtube-1).
See `catalogs/ATTRIBUTION.md` for source hashes, language/availability limits and preservation checks.
Tags are **local title-based classifications**, not source-provided metadata or guaranteed semantic
labels. Food false positives and savoury-baking cases have reviewed overrides in
`catalogs/category-overrides.json`. Other topics retains existing/ambiguous records without making
unsupported topical claims. All source text remains unchanged and searchable.

Browse counts with empty history (tags overlap):

| Category | Videos |
| --- | ---: |
| Food & Cooking | 107 |
| └ Desserts & Baking | 24 |
| └ Meals & Snacks | 83 |
| Travel & Places | 120 |
| Technology & Computing | 177 |
| Science & Engineering | 127 |
| History & Culture | 99 |
| Crafts & DIY | 71 |
| Learning & Study | 138 |
| Sports & Fitness | 66 |
| Other topics | 85 |

The original **elastic** demo remains ID 1002: “Very Easy! I made 300 in one day and Sold them all!
Brilliant idea with leftover fabric”. Its first matching caption runs from
**02:09.400–02:10.920**. A transcript-only match offers **Watch from 02:09 on YouTube**, linking to
`https://www.youtube.com/watch?v=NGs3NPr3xG4&t=129s`. Each matching caption time is clickable;
title matches or untimed transcripts use the regular source URL. Links never record a watch.

Real groups remain `youtube:<sourceVideoId>` unless explicitly annotated otherwise. Similar titles
or shared categories do not establish reposts. Use the sample catalog and **hashing** to demonstrate
known repost removal; **Stop Checking Every Item** remains a transcript-only match.

## Saved state

`data/freshfeed.properties` stores separate Annie/Mel/Rasna histories and shared settings/theme.
The ArrayDeque holds the last W watched entries oldest-first; HashMap counts keep a repeatedly
watched group blocked until all its entries expire. Clearing one profile does not affect another.
Resizing W trims oldest entries across profiles. History and settings save immediately and survive
restart. Version-1 files migrate once to version 2; existing version-2 data is not reset by this upgrade.
Use one running app per data directory. Query and active profile are session choices.

## DSA and time complexity

Expected HashMap costs are used below; word/string comparison lengths are omitted for clarity.
N = catalog videos; V = distinct indexed words; q = distinct query words; P = matching vocabulary
entries and postings visited across those words; M = matching videos before filtering;
E = eligible group winners; t = maximum tags per video; C = categories; F = selected-category results;
R = hidden repost pairs; S = sorted suggestion entries; H = prefix-matching suggestion entries;
B = total text length; U = total distinct per-video title/transcript tokens.

| Stage | Time | What the actual code does |
| --- | --- | --- |
| Suggestions | O(log S + H) | Binary search the sorted word-boundary suffix entries, inspect only the matching range, retain best five by supporting-title count then alphabetically. |
| Indexed scoring | O(q log V + P) | Binary search sorted vocabulary, merge matching posting field flags and add scores. |
| Full-scan scoring | O(B + qU) | Retokenize each video's text and check query prefixes against its tokens. |
| Watched/group filtering | O(M) | Membership counts exclude watches; a HashMap chooses each group's best upload. |
| Repost reporting + full ranking | O(M log M + E log E) | Sort eligible uploads by ID for popup reporting; insert every winner into PriorityQueue and poll every winner. No ten-result cap. |
| Category counts/choices | O(Et + C log C) | Count tags on all eligible winners once; sort the available category labels. |
| Category selection + list model | O((E + R)t + F) | Walk cached ranked results and repost pairs; populate all F rows without rescoring. |
| Initial Browse | O(N log N + Et + C log C) | Assign zero scores to all records, use the same filters/heap and count tags. Later category selections use the row above. |

Startup builds the word index, sorted vocabulary and suggestion entries once. The word index takes
O(B + V log V); suggestion construction/sorting takes O(L + S log S), where L is total title text length.
The Swing list stores all F rows but renders visible rows; fixed cell dimensions avoid measuring every
full transcript just to compute row width. Rendering/selected transcript work also depends on text length.
Algorithm comparison measures per-query work separately from the one-time word-index build; that build
metric excludes the suggestion index, loading and UI. Measurements are illustrative, not a benchmark.

## Files and validation

- `FreshFeedApp.java`: Swing Home, Search/Browse, suggestion popup, details, history, themes and comparison.
- `Video.java`, `SampleVideos.java`, `RealVideos.java`: model, fictional catalog, UTF-8 real JSON loader.
- `Tokenizer.java`, `SearchEngine.java`, `SearchResult.java`: token/prefix rules, index/filter/heap engine, score records.
- `SuggestionIndex.java`: one-time catalog title phrase/suffix list and binary-search suggestions.
- `CategoryResults.java`: cached ranked snapshot, tag counts and order-preserving category selection.
- `DashboardSearch.java`, `AlgorithmComparison.java`: display facts and equivalent full-scan/indexed measurements.
- `WatchHistory.java`, `LocalStore.java`: per-profile queues/counts and local file persistence.
- `MatchText.java`, `AppTheme.java`: safe text highlighting/timestamp links and theme colors.
- `SearchFixtures.java`, `SearchChecks.java`, `RecommendationChecks.java`, `DashboardChecks.java`,
  `CatalogChecks.java`, `OfflineChecks.java`: existing and v2 correctness checks.
- `catalogs/real-videos.json`: offline source records, captions, IDs and shared category tags.
- `catalogs/category-overrides.json`: reviewed local tag corrections, reapplied by the importer.
- `catalogs/ATTRIBUTION.md`: provenance, preservation checks and dataset limitations.
- `tools/import_real_catalog.py`: optional maintenance script using Python DuckDB on downloaded Parquet files;
  it is never invoked by the Java app and adds no Java dependency.
- `data/freshfeed.properties`: saved user data; `lib/`: FlatLaf dependency/license; `.idea/` and
  `FreshFeed.iml`: IntelliJ configuration; `build.ps1`: compilation and all checks.

Run `build.ps1 checks` for all suites. OfflineChecks verifies actual suggestions, recipe child counts,
results beyond the old top ten, full ordering in both modes, category count/selection consistency,
browse filtering, history isolation, unchanged watch state, and known repost handling. Existing limited-K
engine tests remain to protect the reusable engine and the independently limited Home recommendations.
No entire-catalog YouTube playback verification is claimed; links may later become unavailable.

Desktop verification at 1180 × 720 covered Home, mouse-selected autocomplete, uncapped Search,
recipe category selection, Light/Dark switching with the selected category preserved, Browse without
a query, and reaching the last of 83 Meals & Snacks results. Tests used `out/offline-v2-check`;
the normal saved file was unchanged. All correctness suites passed. External video playback was
not retested for the expanded catalog.


Natural-language query update: `how`, `to`, and `a` are ignored by the shared tokenizer.
`how to bake a cake` searches and highlights only `bake` and `cake`, retaining prefix matching.
Search ranking and content-group selection prefer more distinct matched query terms, then the
existing +3 title/+1 transcript score, then ascending video ID. Single-term matches remain eligible.
Both full scan and indexed search follow this order in both modes. An ignored-words-only query
asks for a more specific keyword. Home recommendation scoring remains unchanged.
