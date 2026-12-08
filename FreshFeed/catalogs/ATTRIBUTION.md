# Real-video demo attribution

Source dataset: [arrmlet/data-universe-youtube-1](https://huggingface.co/datasets/arrmlet/data-universe-youtube-1).
The dataset card credits SN13 / Macrocosmos, powered by Bittensor, and declares MIT licensing.
The card describes multilingual videos with English translations. Caption text is preserved as supplied,
including translation/recognition errors. Video titles and URLs are the source row values.

Retrieved complete rows through the Hugging Face rows API, default configuration, train split,
offset 100, length 100. The API marked all selected rows with empty truncated_cells.
Selected dataset row indices are 104, 106, 118, 131, and 192. Each record retains its row index,
channel, source video ID, source URL, and dataset name. Captions contain original text and numeric
start/end seconds with the original fractional values. All original 1,265 segments were retained.

YouTube watch-page player responses reported status OK for all five selected IDs during this session
(2026-11-12). This verifies availability reported to this environment. Actual playback was not tested.
NGs3NPr3xG4 reported playableInEmbed=false, so use its YouTube watch page.
Excluded 5hWuNjyraNY because its player response reported Video unavailable.
Excluded kX2cYu0RF5I because its caption timing assigned an implausibly long paragraph to nine seconds.

FreshFeed stores explicit stable local IDs (the original five remain 1001–1005) and content groups youtube:<sourceVideoId>.
These group labels identify the source upload. No cross-upload duplicate relationships were inferred.

## Historical 300-record checkpoint (2026-11-13)

The rows API returned HTTP 503, so the expansion reads complete rows from
`transcripts_part_1.parquet` (70,821,520 bytes, 10,000 rows). SHA-256:
`f119e753b7c1cd305d0b937046fa2f89233f9969fcb2002740c24216fab5c7f1`.
The source shard is temporary import material, not a Java runtime dependency.

That checkpoint contained **300 unique source video IDs and 64,294 caption segments**.
All titles, source URLs, caption texts, fractional starts/ends, and source row indices were
checked against the Parquet source. Existing records were kept; new records were appended.
No caption text was shortened, translated, or fabricated. Two candidate videos with zero-length
caption segments were excluded as entire records rather than silently dropping their segments.

Selection used English-title/English-caption heuristics and shared title-topic keywords:
39 cooking, 60 technology, 47 history, 37 travel, 34 science, 34 crafts, 10 exercise, 17 learning, 17 sports,
plus the 5 original demos. `selectionTopic` is a local lexical selection label, **not a dataset tag
or a verified semantic classification**. Home suggestions use title words, not these labels.
The dataset includes translations and noisy material; this is not an editorial accuracy review.
New URLs are preserved from source and structurally validated; availability/playback of all 300
was not tested. The earlier five-video availability check above is historical, not a current guarantee.

The earlier importer accepted part 1 and stopped at 300. Offline v2 replaces that maintenance
workflow with the three-file command below; Java itself needs no added dependency.
No repost annotation exists in these selected rows. The importer also avoids repeated titles and
nursery-rhyme/song clips to keep this selection varied and useful; that is selection, not a claim
that equal titles prove repeated content. Different source IDs remain separate. Only explicitly supplied `contentGroupId` annotations may merge uploads.
The fictional sample catalog remains available for the known-repost popup demonstration.

Source links open externally in the browser; no video files were downloaded.

## Offline v2 expansion (2026-11-13)

The v2 catalog contains **959 unique source videos and 189,339 complete caption segments**.
It preserves every previous 300 record's existing fields, including IDs and all fractional times;
only local categories were added. Source metadata/captions for all 959 were compared with complete
Parquet rows. Saved application history was compared byte-for-byte with the pre-upgrade backup.

The importer inspected all 26,241 rows across these source shards:

| Source file | SHA-256 |
| --- | --- |
| transcripts_part_1.parquet | f119e753b7c1cd305d0b937046fa2f89233f9969fcb2002740c24216fab5c7f1 |
| transcripts_part_2.parquet | 8f3a63264cdcc07746b30662ae2cf0d0a62e0ca7cfa7e73027278de7863cb38c |
| transcripts_part_3.parquet | 2b22387038f2ddb21e6777a9663c7cda1a5d830ed6dc6a9d3615eae2d6b27691 |

New records retain `sourceFile` and a global `datasetRow` (part 1 starts at 0, part 2 at 10000,
part 3 at 20000). Existing provenance fields are unchanged. The import aims at 1,000 and stops
at the usable unique candidates available under its English-title/caption and category rules;
no transcripts are fabricated or cut to fill the remaining places. Existing records are not dropped.

`categories` are locally supplied title-based classifications, NOT dataset-provided tags.
They include Food & Cooking and its Desserts & Baking / Meals & Snacks children, Travel & Places,
Technology & Computing, Science & Engineering, History & Culture, Crafts & DIY, Learning & Study,
and Sports & Fitness. `Other topics` keeps ambiguous/legacy subjects without guessing a category.
Forty reviewed corrections in `category-overrides.json` remove food false positives such as Cook
County, Daily Bread devotionals, fiction and title bait, and correct savoury baked meals. The
classification is a beginner-project metadata aid, not an exhaustive semantic/content review.

Autocomplete uses actual normalized title phrases only; it does not invent phrases from category
names. Both search filters and Browse read the same stored category arrays. Categories are not
used to merge uploads or alter relevance scores. Every real source ID still has its own group,
unless a record explicitly supplies a shared `contentGroupId` annotation.

Rebuild/maintain with optional Python DuckDB:
`python tools/import_real_catalog.py <part1.parquet> <part2.parquet> <part3.parquet>`.
This preserves existing IDs, reapplies category overrides and writes the UTF-8 offline JSON.
Java does not invoke this tool or make dataset/API requests. Source captions may contain translation
or recognition errors. All 959 source links have not been playback-tested; the earlier five-link
availability check above remains historical. No video/media files were downloaded.
