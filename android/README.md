# reirei memo（Android版）

画面は `app/src/main/assets/index.html`、橋渡しは `MainActivity.java`。
`main` に push すると GitHub Actions が APK を組み立て、Releases の `latest` に `reirei-memo.apk` を置く。

メモはアプリ内のファイル（memos.json）に保存する。通信はしない。
