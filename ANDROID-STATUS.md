# Android prototype status

This branch adds a deliberately small Android shell for the first end-to-end experiment.

- Pick an image from device storage.
- Upload it to Yandex reverse image search (general web image search).
- Extract AliExpress URLs from the returned result HTML.
- Try candidate item pages in order and open the first reachable product URL.
- If automated extraction yields no confirmed product, open the search results page for manual inspection.

## Important limitations

Search engines can change their HTML, rate-limit requests, or show bot challenges. This prototype is not guaranteed to find a result for every image. It does not use paid API keys. The Python PicImageSearch library remains in the repository; this initial Android shell uses a small native Java implementation to avoid bundling a large Python runtime and native dependencies.

The first build is a technical prototype, not yet a verified production release. Live image-search validation is still required.
