# zerotrust standalone landing preview

Static HTML/CSS/JavaScript with no dependencies, remote fonts, analytics, credentials or upload endpoints. Phone artwork is an original CSS illustration explicitly labelled as such. Theme choice is the only stored value (browser localStorage); FAQ uses native accessible details/summary. Reduced motion is respected.

From repository root:

```sh
python3 -m http.server 4173 --bind 127.0.0.1 --directory landing
```

Open http://127.0.0.1:4173/ . Stop with Ctrl+C. This is a local preview, not publication or a new server route. Repository/Actions/status links point to the real GitHub project; development branch content may lag local uncommitted changes. No production download/audit/availability claim is made.
