# Bundled Offline Word List Sources & License

The offline frequency word lists bundled in this directory are derived from:

- **Repository:** `https://github.com/hermitdave/FrequencyWords`
- **Dataset:** OpenSubtitles 2018 frequency word lists (`en_50k.txt` and `bn_50k.txt`)
- **License:** MIT License (Copyright (c) 2016 Hermit Dave)
- **Subset bundled & frequency weight note:**
  - `en_words.txt` (5,983 lines): vocabulary and mid/tail counts come from `en_50k.txt` (OpenSubtitles 2018), while the top everyday words and common contractions were manually supplemented and assigned rounded priority weights (e.g., `999999`, `900000`, `850000`…) for better keyboard ranking. Split fragments like `don`/`didn`/`isn` are excluded.
  - `bn_words.txt` (4,000 lines): vocabulary and mid/tail counts come from `bn_50k.txt` (OpenSubtitles 2018, filtered to Unicode Bangla `U+0980–U+09FF` plus ZWNJ/ZWJ, standalone punctuation excluded), while the top everyday Bangla words were manually supplemented and assigned rounded priority weights (e.g., `90000`, `89500`, `89000`…) for responsive suggestion ordering.
  - Because top weights are manually adjusted, these files are **modified derivatives**, not verbatim copies of the raw upstream frequency files.

These word lists are used purely offline on the device to provide word suggestions and English auto-correct with zero network access.

```
MIT License

Copyright (c) 2016 Hermit Dave

Permission is hereby granted, free of charge, to any person obtaining a copy
of this software and associated documentation files (the "Software"), to deal
in the Software without restriction, including without limitation the rights
to use, copy, modify, merge, publish, distribute, sublicense, and/or sell
copies of the Software, and to permit persons to whom the Software is
furnished to do so, subject to the following conditions:

The above copyright notice and this permission notice shall be included in all
copies or substantial portions of the Software.

THE SOFTWARE IS PROVIDED "AS IS", WITHOUT WARRANTY OF ANY KIND, EXPRESS OR
IMPLIED, INCLUDING BUT NOT LIMITED TO THE WARRANTIES OF MERCHANTABILITY,
FITNESS FOR A PARTICULAR PURPOSE AND NONINFRINGEMENT. IN NO EVENT SHALL THE
AUTHORS OR COPYRIGHT HOLDERS BE LIABLE FOR ANY CLAIM, DAMAGES OR OTHER
LIABILITY, WHETHER IN AN ACTION OF CONTRACT, TORT OR OTHERWISE, ARISING FROM,
OUT OF OR IN CONNECTION WITH THE SOFTWARE OR THE USE OR OTHER DEALINGS IN THE
SOFTWARE.
```
