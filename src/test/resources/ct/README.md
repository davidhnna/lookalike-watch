# CT test fixtures

Real responses from Let's Encrypt's `Sycamore2027h1` Static CT API log, captured on 2026-11-29 by
`CtLiveTest` (`./gradlew liveTest` writes fresh copies to `build/ct-fixtures/`).

| File | What |
|---|---|
| `checkpoint` | Signed checkpoint (signed note), verbatim |
| `tile.bin` | One full data tile (256 `TileLeaf` entries), decompressed |
| `log.txt` | Log description, log ID, public key, submission URL, monitoring URL, tile index |

All of it is public Certificate Transparency data.
