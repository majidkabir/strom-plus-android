# Google Play listing

Everything the Play Console asks for, in English (en-GB) and Danish (da-DK):

| File | Play Console field |
| --- | --- |
| `<locale>/title.txt` | App name (max 30) |
| `<locale>/short_description.txt` | Short description (max 80) |
| `<locale>/full_description.txt` | Full description (max 4000) |
| `<locale>/feature_graphic.png` | Feature graphic (1024 x 500) |
| `<locale>/phone/*.png` | Phone screenshots (1440 x 2560, 9:16) |
| `icon-512.png` | App icon (512 x 512) |

The texts and captions are the iOS app's App Store texts (same wording in both apps).

Screenshots: CI draws the raw screens (`StoreShots` test) onto the `screenshots` branch as
`store-<lang>-<n>-<name>.png`; `python3 store/frame.py <folder with them>` adds the captions from `captions.json`.
