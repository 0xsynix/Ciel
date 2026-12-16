# Ciel Intelligence: how it fits together

Everything runs on the device. No prompt, listening history or taste signal leaves the phone, except the searches the Studio sends to YouTube Music and your own sources, which are the same searches the search box sends.

## AI Playlist Studio

```
prompt ──▶ RuleIntentParser ──▶ PlaylistBrief (editable)
                                    │
                                    ▼
                              QueryPlanner ──▶ DiscoveryQuery × n
                                    │
             ┌──────────────────────┼──────────────────────┐
             ▼                      ▼                      ▼
     YtSongProvider        YtPlaylistProvider     YtArtistRadioProvider   MusicSourceProvider (each source)
             └──────────────────────┼──────────────────────┘
                                    ▼
                    candidate pool (deduped by PlaylistRanker.identity)
                                    ▼
          PlaylistRanker: hard rules ▶ score ▶ MMR diversity + artist cap ▶ locked tracks kept
                                    ▼
                    Sequencer: energy curve, no artist twice in a row
                                    ▼
                         draft ▶ edit ▶ save (createPlaylistWithVideoIds)
```

- **Shared, platform-free** (`shared/.../data/intelligence/`): `PlaylistBrief`, `IntentParser`, `Lexicon`, `PlaylistEngine` (planner, provider interface, engine), `PlaylistRanker`, `Sequencer`. Tested on the JVM in `PlaylistIntelligenceTest`.
- **Android** (`app/.../ai/`): the providers, `localTaste()`, `TasteFeedback`, `AiModels`, `StudioViewModel`. Screen: `ui/screens/StudioScreen.kt`. Route: `AppRoute.Studio`.
- Discovery is separate from playback. A provider only says a song exists. Playing it still goes through `SourceResolver` as usual.
- The parser is rule-based. `IntentParser` is an interface, so a model-backed parser can replace it without touching the engine.
- `SemanticScorer` is the hook for the optional text-embedding model. While no model is installed it is null, and ranking uses search relevance, taste and diversity only.

## Taste

- `localTaste()` combines play counts from `ListeningStats` (Replay) with explicit signals from `TasteFeedback`.
- `TasteFeedback` keeps likes and dislikes, Studio removals, "more/less like this" and saves in `files/ai/feedback.json`, capped at 2,000 events.
- It is kept apart from Replay, so learning never changes listening totals. Settings → Back up and restore → "Forget what Ciel learned" clears it.

## Models

`AiModels` downloads optional models only when the listener asks. Downloads resume after an interruption, are checked against size and SHA-256 before an atomic rename, and can be deleted. Nothing is bundled in the APK. See [AI_MODEL_CATALOG.md](AI_MODEL_CATALOG.md).
