# Adding 3D characters

Use original characters, or ones whose licence allows commercial use.

## Quick way, on the phone

Choose a filter → **Mine** → **Add a character**, then pick a `.glb` file. Idle, walk and run are found from the animation names; every other animation becomes a move button.

## Shipping one with the app

Make a folder in `app/src/main/assets/characters/<id>/` with `character.json`, the GLB and any sounds. No code changes are needed. `mochi` is a working example. The same files in a ZIP can be added on the phone.

| Field | Meaning |
|---|---|
| `id`, `name` | unique id, name shown on the card |
| `color` | card colour, `#RRGGBB` |
| `categories` | `VIRAL`, `CATS`, `FESTIVE`, `PALS`, `MONSTERS`, `ANIME`, `SPOOKY`, `RIDES` |
| `order` | place in the lists, lowest first |
| `hot` | shows the HOT badge |
| `model` | GLB file name |
| `height` | size in the room; 1.0 matches the other characters |
| `yaw` | degrees to turn the model if it doesn't face forward (+Z) |
| `idle`, `walk`, `run` | animation names inside the GLB |
| `moves` | buttons: `label`, `clip` (animation name), optional `sound` (the shipped ones have none: sounds have their own tab) |

`sound` is a built-in one (`dance`, `wave`, `jump`, `spin`, `flip`, `fly`), a sound board one (`boom`, `airhorn`, `womp` and the rest in `record/Memes.kt`) or a 16-bit PCM `.wav` in the folder.

## What the model can contain

- glTF 2.0 binary (`.glb`) with everything inside the one file
- Skeleton up to 256 bones, any number of animations
- Base colour textures (PNG or JPEG), vertex colours, transparency
- Up to 300,000 points and 60 MB. For smooth filming on cheaper phones aim for under 30,000 points

Not supported: Draco, Meshopt or KTX2 compression, and shape keys (they are ignored or refused).

## Making the shipped characters

    python tools/studio.py [--preview sheet.png] [id ...]      (needs numpy, scipy, scikit-image, Pillow and Blender)
    python tools/people.py                                     the welcome pictures

- `tools/cast.py`, `tools/cast2.py` – the characters: shapes, paint and moves. `SHELVES` in `cast2.py` sets categories and order.
- `tools/party.py` – Christmas Party, a group scene: joins five of the characters and their presents into one model. Run it again after changing any of them.
- `tools/font.py` – the lettering for names and titles. Letters it does not have fall back to the phone's font.
- `tools/parts.py` – shared shapes, skeleton and dance moves.
- `tools/studio.py` – builds the mesh, paints the texture, adds knees and elbows, keeps feet on the floor, writes the GLB. Blender (`unwrap_blender.py`) only simplifies and unwraps.

Every shipped character also sends its own notification: add its line to `notify/Notes.kt` (a move, the second to freeze it at, a speech bubble, a title and one short line). A test checks that nobody is missing and no two are the same.

`thumb.webp` is the card picture. Without it the app draws one itself on first start, so after changing a character delete it, run the app once, and copy the PNG from `cache/thumbs` back as WebP.

All characters are our own designs. Please don't add characters, cars or logos that belong to someone else: Google Play removes apps for that.
