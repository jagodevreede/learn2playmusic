# Setup-screen background images — prompts and how they were generated

All images in this folder are static assets generated offline during development with
OpenRouter's Image API (`POST https://openrouter.ai/api/v1/images`) and the
`OPENROUTER_API_KEY` environment variable. The app never calls OpenRouter at runtime and
does not contain the key.

Common generation settings: `aspect_ratio: "3:2"`, `resolution: "1K"` (outputs are
1248×832 or similar), `response_format: "b64_json"`, one image per call.

## Current pipeline

1. `alt-muse-image-2.jpg` — empty room base from `meta/muse-image-2` using
   `base-loft-evening.jpg` and `base-loft-golden-hour.jpg` as `input_references`.
2. `baritone-sax-scale-a2.jpg` — baritone sax placed and scale-corrected using
   `google/gemini-nano-banana-3` (final step uses `baritone-sax-scale-a.jpg` as the reference).
3. `base-loft-muse-scaled.jpg` — the sax and its stand removed from
   `baritone-sax-scale-a2.jpg`, leaving the clean room with the tall music stand.
4. `instr-*.jpg` — each instrument added to `base-loft-muse-scaled.jpg` with
   `google/gemini-nano-banana-3`; the left framed print gets an illustration of that
   instrument.

## Current assets

### `alt-muse-image-2.jpg`

Model: `meta/muse-image-2`. Input references: `base-loft-evening.jpg` (composition), `base-loft-golden-hour.jpg` (style). Also used for the model comparison below and for the first baritone-sax attempts.

```text
Stylized 3D-rendered game menu background, modern mobile-game illustration quality, warm golden-hour lighting with rich textures and a softly painterly finish, horizontal 3:2 composition. A cozy student music loft in the evening. Low camera near waist height looking across a warm oak floor. On the left, a large industrial window lets low golden sunset light stream in, casting long warm shafts and soft window-frame shadows across the room; white-painted brick wall, a wooden desk with a warm desk lamp, laptop, mug and a few music sheets, floating shelves with books and trailing green plants, headphones resting on a wooden chair. The back wall is a warm vertical wood-slat feature wall with a tasteful arrangement of charcoal acoustic foam panels and wooden acoustic panels, and a couple of simple framed prints. Against the back wall, right of center, stands a black metal music stand holding open sheet music with visible staves, softly lit by the sunset and lamp glow. The right side of the foreground is still a clean, empty expanse of wooden floor in a warm pool of light, extending from the bottom edge up to about two-thirds of the image height, completely clear of furniture and objects, reserved as a stage for an instrument added later. The back wall and mid-ground are furnished enough that the room feels lived-in and not empty, while the foreground floor stays open. The left and center stay slightly calmer and darker so menu cards can sit on top. Shallow depth of field, palette of amber, honey wood, golden sunlight, cream brick and muted green plants. No people, no other musical instruments, no string lights, no fairy lights, no readable text, no logos, no UI elements.

```

### `baritone-sax.jpg`

Model: `google/gemini-nano-banana-3`. Input reference: `alt-muse-image-2.jpg`. First sax attempt (instrument too large relative to the room).

```text
Edit this base image by adding a large baritone saxophone resting upright on a sturdy black floor stand in the empty foreground floor area on the right side of the room. The saxophone is the hero of the image: a full-size baritone sax with a rich warm golden-brass lacquer finish, curved body, large upturned bell, detailed keys and pearl key touches, dark mouthpiece, standing at a natural three-quarter angle facing slightly left toward the room. It is placed close to the camera on the wooden floor, occupying much of the right foreground from near the bottom edge up to about three-quarters of the image height, and casts a soft realistic shadow and warm golden reflections on the floor. Warm sunset light from the left window catches the brass, matching the existing lighting, color palette and soft stylized 3D-rendered cozy game-art style of the room. Keep everything else in the room unchanged: the window, brick wall, desk with laptop and lamp, chair with headphones, acoustic panels, framed music prints, plant and the black music stand with sheet music against the back wall. No people, no other instruments, no readable text, no logos, no UI elements.

```

### `baritone-sax-scale-a.jpg`

Model: `google/gemini-nano-banana-3`. Input reference: `alt-muse-image-2.jpg`. Reframed closer to fix scale.

```text
Recreate this scene as a tighter, closer medium shot of the same cozy student room, zoomed in so the room and its furniture appear about 1.6 times larger in the frame than in the reference image while keeping the same 3:2 aspect ratio and the same stylized cozy 3D-rendered game-art style, warm golden sunset light and palette. Keep all the same objects, cropped closer at the edges: white brick wall with the large sunset window at the left edge, wooden desk with lamp, laptop and headphones at the left, wooden chair, charcoal and wooden acoustic panels, two framed music prints, potted plant, and a tall full-size black music stand with open sheet music against the back wall. Add a real-world-scale golden baritone saxophone resting upright on a sturdy black floor stand in the right foreground on the wooden floor, slightly in front of and to the right of the music stand. Physically believable proportions: the baritone saxophone on its stand is about the same height as the full-size music stand beside/behind it — the top of the sax reaches roughly the height of the top of the sheet music and only the lower third of the framed prints; the music stand appears only slightly shorter than the saxophone; the wooden chair backrest is about two-thirds the saxophone height. The saxophone is still the hero of the right foreground and occupies about 55 to 60 percent of the image height; the music stand behind it occupies about 45 to 50 percent of the image height. Camera at standing eye level with a natural 50 mm lens, minimal wide-angle distortion. Warm sunset light catches the golden brass; soft matching shadow and warm reflections on the wooden floor. No people, no other instruments, no readable text, no logos, no UI elements.

```

### `baritone-sax-scale-a2.jpg`

Model: `google/gemini-nano-banana-3`. Input reference: `baritone-sax-scale-a.jpg`. Chosen baritone image; music stand made taller/full-size.

```text
Refine this image while keeping the exact same composition, framing, camera angle, room, golden sunset lighting, stylized cozy 3D-rendered game-art style and palette. Keep the golden baritone saxophone on its black floor stand in the right foreground at the same large size and prominence, but improve the realism of the scale relationship with the room: make the black music stand with open sheet music a tall full-size orchestral music stand, roughly 40 percent taller than in this image, so its sheet music top sits just below the top of the saxophone and the two objects read as almost the same height (music stand about 85 to 90 percent of the saxophone's on-screen height). Move the saxophone's floor stand slightly further back and a little to the left so it stands right beside the music stand at nearly the same depth, with the base of the sax stand sitting at a similar floor line to the music stand base (only slightly lower in frame). Keep the saxophone itself the same height on screen as now, around half the image height, with realistic golden-brass proportions, soft matching warm shadow and golden reflections on the wooden floor. Keep the desk, laptop, lamp, chair with headphones, plant, acoustic panels, framed prints, window and walls exactly as they are. No people, no other instruments, no readable text, no logos, no UI elements.

```

### `base-loft-muse-scaled.jpg`

Model: `google/gemini-nano-banana-3`. Input reference: `baritone-sax-scale-a2.jpg`. Clean empty room used as the base for all instruments.

```text
Edit this image to remove the golden baritone saxophone and its black floor stand completely, leaving the cozy student room empty again. Seamlessly reconstruct everything behind and under where the saxophone stood: the vertical warm wood-slat wall, the wooden baseboard, the wooden floorboards and the existing golden sunset light patches and warm shadows, matching the surrounding texture, perspective, lighting and color exactly. Keep every other part of the image completely unchanged: the same framing and camera angle, the tall black music stand with open sheet music against the back wall, the desk with laptop, lamp and headphones, wooden chair, potted plant, acoustic panels, framed music prints, shelves, window with golden sunset, brick wall, and the same cozy stylized 3D-rendered game-art style. The right foreground floor must be clean and open, ready for an instrument to be added later. No musical instruments, no people, no readable text, no logos, no UI elements.

```

### `instr-baritone-sax.jpg`

Model: `google/gemini-nano-banana-3`. Input reference: `base-loft-muse-scaled.jpg`.

```text
Edit this room image by adding a golden baritone saxophone resting upright on a sturdy black floor stand in the right foreground on the wooden floor, to the right of the tall black music stand. Match real-world scale: the baritone saxophone on its stand is about the same height as the tall music stand, its top roughly level with the top of the sheet music, its stand feet resting near the same floor line as the music stand feet, slightly closer to the camera. It is the hero of the right foreground, occupying about 46 percent of the image height: warm golden-brass lacquer, curved body, large bell, detailed keys with mother-of-pearl touches, dark mouthpiece, three-quarter angle facing slightly left. Soft matching shadow and warm golden reflections on the wooden floor. Keep the rest of the room exactly as in the reference image: same framing, camera angle, golden sunset lighting, cozy stylized 3D-rendered game-art style and palette, window, brick wall, desk with laptop and lamp, chair with headphones, potted plant, acoustic panels and tall black music stand with sheet music against the back wall. Also update the wall art: the two framed prints on the wall should now include a picture of the instrument — replace the left framed print with a simple warm-toned stylized illustration of the same instrument (no readable text), while the right framed print keeps the musical notes. No people, no other musical instruments, no readable text, no logos, no UI elements.

```

### `instr-alto-sax.jpg`

Model: `google/gemini-nano-banana-3`. Input reference: `base-loft-muse-scaled.jpg`.

```text
Edit this room image by adding a golden alto saxophone resting upright on a sturdy black floor stand in the right foreground on the wooden floor, to the right of the tall black music stand. Match real-world scale: the alto saxophone on its stand is sized to the room, about 40 percent of the image height, noticeably more compact than the tall music stand, its top just below the top of the sheet music and its stand feet resting slightly in front of the music stand's floor line. It is the clear hero of the right foreground: warm golden-brass lacquer, curved body, upturned bell, detailed keys with mother-of-pearl touches, dark mouthpiece, three-quarter angle facing slightly left. Soft matching shadow and warm golden reflections on the wooden floor. Keep the rest of the room exactly as in the reference image: same framing, camera angle, golden sunset lighting, cozy stylized 3D-rendered game-art style and palette, window, brick wall, desk with laptop and lamp, chair with headphones, potted plant, acoustic panels and tall black music stand with sheet music against the back wall. Also update the wall art: the two framed prints on the wall should now include a picture of the instrument — replace the left framed print with a simple warm-toned stylized illustration of the same instrument (no readable text), while the right framed print keeps the musical notes. No people, no other musical instruments, no readable text, no logos, no UI elements.

```

### `instr-tenor-sax.jpg`

Model: `google/gemini-nano-banana-3`. Input reference: `base-loft-muse-scaled.jpg`.

```text
Edit this room image by adding a golden tenor saxophone resting upright on a sturdy black floor stand in the right foreground on the wooden floor, to the right of the tall black music stand. Match real-world scale: the tenor saxophone on its stand is sized to the room, about 40 percent of the image height, a little smaller than the tall music stand, its top just below the top of the sheet music and its stand feet resting slightly in front of the music stand's floor line. It is the clear hero of the right foreground: warm golden-brass lacquer, curved body with a slight bend in the neck, large upturned bell, detailed keys with mother-of-pearl touches, dark mouthpiece, three-quarter angle facing slightly left. Soft matching shadow and warm golden reflections on the wooden floor. Keep the rest of the room exactly as in the reference image: same framing, camera angle, golden sunset lighting, cozy stylized 3D-rendered game-art style and palette, window, brick wall, desk with laptop and lamp, chair with headphones, potted plant, acoustic panels and tall black music stand with sheet music against the back wall. Also update the wall art: the two framed prints on the wall should now include a picture of the instrument — replace the left framed print with a simple warm-toned stylized illustration of the same instrument (no readable text), while the right framed print keeps the musical notes. No people, no other musical instruments, no readable text, no logos, no UI elements.

```

### `instr-soprano-sax.jpg`

Model: `google/gemini-nano-banana-3`. Input reference: `base-loft-muse-scaled.jpg`.

```text
Edit this room image by adding a golden straight soprano saxophone resting upright on a sturdy black floor stand in the right foreground on the wooden floor, to the right of the tall black music stand. Match real-world scale: the straight soprano saxophone on its stand is sized to the room, about 34 percent of the image height, clearly smaller than the tall music stand, its top around the lower half of the sheet music and its stand feet resting in front of the music stand's floor line. It is the clear hero of the right foreground: sleek straight golden-brass body, small upturned bell, detailed keys with mother-of-pearl touches, dark mouthpiece, slight three-quarter angle. Soft matching shadow and warm golden reflections on the wooden floor. Keep the rest of the room exactly as in the reference image: same framing, camera angle, golden sunset lighting, cozy stylized 3D-rendered game-art style and palette, window, brick wall, desk with laptop and lamp, chair with headphones, potted plant, acoustic panels and tall black music stand with sheet music against the back wall. Also update the wall art: the two framed prints on the wall should now include a picture of the instrument — replace the left framed print with a simple warm-toned stylized illustration of the same instrument (no readable text), while the right framed print keeps the musical notes. No people, no other musical instruments, no readable text, no logos, no UI elements.

```

### `instr-clarinet.jpg`

Model: `google/gemini-nano-banana-3`. Input reference: `base-loft-muse-scaled.jpg`.

```text
Edit this room image by adding a black clarinet resting upright on a sturdy black floor stand in the right foreground on the wooden floor, to the right of the tall black music stand. Match real-world scale: the clarinet on its stand is sized to the room, about 33 percent of the image height, clearly smaller than the tall music stand, its top around the lower half of the sheet music and its stand feet resting in front of the music stand's floor line. It is the clear hero of the right foreground: dark grenadilla wood body, gleaming silver keys and rings, flared bell at the bottom and a dark mouthpiece at the top, slight three-quarter angle. Soft matching shadow and warm golden reflections on the wooden floor. Keep the rest of the room exactly as in the reference image: same framing, camera angle, golden sunset lighting, cozy stylized 3D-rendered game-art style and palette, window, brick wall, desk with laptop and lamp, chair with headphones, potted plant, acoustic panels and tall black music stand with sheet music against the back wall. Also update the wall art: the two framed prints on the wall should now include a picture of the instrument — replace the left framed print with a simple warm-toned stylized illustration of the same instrument (no readable text), while the right framed print keeps the musical notes. No people, no other musical instruments, no readable text, no logos, no UI elements.

```

### `instr-trumpet.jpg`

Model: `google/gemini-nano-banana-3`. Input reference: `base-loft-muse-scaled.jpg`.

```text
Edit this room image by adding a golden trumpet resting on a compact black floor stand in the right foreground on the wooden floor, to the right of the tall black music stand, with its bell pointing upward. Match real-world scale: the trumpet on its stand is sized to the room, about 32 percent of the image height, clearly smaller than the tall music stand, its top around the lower half of the sheet music and its stand base resting in front of the music stand's floor line on the wooden floor. It is the clear hero of the right foreground: warm golden-brass trumpet with coiled tubing, three valves, flared bell pointing up, slight three-quarter angle. Soft matching shadow and warm golden reflections on the wooden floor. Keep the rest of the room exactly as in the reference image: same framing, camera angle, golden sunset lighting, cozy stylized 3D-rendered game-art style and palette, window, brick wall, desk with laptop and lamp, chair with headphones, potted plant, acoustic panels and tall black music stand with sheet music against the back wall. Also update the wall art: the two framed prints on the wall should now include a picture of the instrument — replace the left framed print with a simple warm-toned stylized illustration of the same instrument (no readable text), while the right framed print keeps the musical notes. No people, no other musical instruments, no readable text, no logos, no UI elements.

```

### `instr-french-horn.jpg`

Model: `google/gemini-nano-banana-3`. Input reference: `base-loft-muse-scaled.jpg`.

```text
Edit this room image by adding a golden French horn resting on a black horn stand in the right foreground on the wooden floor, to the right of the tall black music stand. Match real-world scale: the French horn on its stand is sized to the room, about 36 percent of the image height, clearly smaller than the tall music stand, its top around the sheet music height and its stand base resting in front of the music stand's floor line on the wooden floor. It is the clear hero of the right foreground: warm golden-brass French horn with circular coils, valve levers, and a wide flared bell, slight three-quarter angle. Soft matching shadow and warm golden reflections on the wooden floor. Keep the rest of the room exactly as in the reference image: same framing, camera angle, golden sunset lighting, cozy stylized 3D-rendered game-art style and palette, window, brick wall, desk with laptop and lamp, chair with headphones, potted plant, acoustic panels and tall black music stand with sheet music against the back wall. Also update the wall art: the two framed prints on the wall should now include a picture of the instrument — replace the left framed print with a simple warm-toned stylized illustration of the same instrument (no readable text), while the right framed print keeps the musical notes. No people, no other musical instruments, no readable text, no logos, no UI elements.

```

## Exploration / earlier variants

### `base-loft-morning.jpg`

Model: `google/gemini-nano-banana-3`. No input references.

```text
Stylized 3D-rendered game menu background, modern mobile-game illustration quality, painterly soft lighting, horizontal 3:2 composition. A cozy student practice loft in the morning: a large industrial window on the left with soft sunlight streaming in, white-painted brick and warm wood walls, a row of charcoal acoustic foam panels and two wooden acoustic panels on the back wall, a small desk with a laptop, a mug and a few sheets of music softly out of focus, a shelf with books and a potted plant, headphones draped over a chair in the far background. The camera sits low, about waist height, looking across a warm oak floor. The right 45% of the frame is a large, completely empty patch of sunlit floor extending from the bottom edge up to about two-thirds of the image height — clean, continuous, uncluttered, reserved as a stage for an instrument to be placed there later, with nothing on it. The left and center stay calmer and slightly darker so menu cards can sit on top. Shallow depth of field, soft morning palette of cream, honey wood, muted green plants and pale blue sky. No people, no musical instruments, no music stands in the foreground, no text, no logos, no UI elements.

```

### `base-loft-golden-hour.jpg`

Model: `google/gemini-nano-banana-3`. No input references.

```text
Stylized 3D-rendered game menu background, modern mobile-game illustration quality, cinematic warm lighting, horizontal 3:2 composition. The same kind of cozy student practice loft at golden hour: low late-afternoon sun through a large window on the left casting a long warm strip of light across the wooden floor, white-painted brick and wood walls, charcoal acoustic foam panels and wooden acoustic panels on the back wall, a desk with a small warm lamp, laptop and music sheets out of focus, a shelf with books and trailing plants, dusk-blue shadows in the corners. Low camera near waist height looking across the floor. The right 45% of the frame is a large, completely empty expanse of wooden floor glowing in the warm light, extending from the bottom edge up to about two-thirds of the image height — clean, continuous, nothing on it, reserved as a stage for an instrument added later. Left and center calmer and darker for menu cards. Soft depth of field, palette of amber, honey wood, dusty blue shadows and deep green. No people, no musical instruments, no music stands in the foreground, no text, no logos, no UI elements.

```

### `base-night-practice-room.jpg`

Model: `google/gemini-nano-banana-3`. No input references.

```text
Stylized 3D-rendered game menu background, modern mobile-game illustration quality, moody cozy lighting, horizontal 3:2 composition. A student practice room in a loft at night: rain-streaked window on the left with blurred city lights bokeh outside, warm desk lamp and a string of small fairy lights, charcoal acoustic foam panels and a wooden acoustic panel on the wall, a record shelf and a bookcase softly out of focus, a hoodie thrown over an armchair in the far background. Low camera near waist height looking across a dark wooden floor. The right 45% of the frame is a large, completely empty area of floor in a warm pool of lamplight, extending from the bottom edge up to about two-thirds of the image height — clean, continuous, nothing on it, reserved as a stage for an instrument added later. Left and center calmer and darker for menu cards. Shallow depth of field, palette of warm amber, deep teal night blue and dark wood. No people, no musical instruments, no music stands in the foreground, no text, no logos, no UI elements.

```

### `base-loft-evening.jpg`

Model: `google/gemini-nano-banana-3`. No input references.

```text
Stylized 3D-rendered game menu background, modern mobile-game illustration quality, warm dusk lighting, horizontal 3:2 composition. A cozy student practice loft at dusk: leftover blue evening light through a large window on the left, a warm desk lamp and fairy lights switched on, white-painted brick and wood walls with charcoal acoustic foam panels and two wooden acoustic panels, a desk with laptop, mug and blurred music sheets, shelves with books and plants, headphones on a chair. Low camera near waist height looking across a warm wooden floor. The right 45% of the frame is a large, completely empty area of floor lit by a soft warm pool of lamplight, extending from the bottom edge up to about two-thirds of the image height — clean, continuous, nothing on it, reserved as a stage for an instrument added later. Left and center calmer and darker for menu cards. Shallow depth of field, palette of amber lamp light, dusk blue and honey wood. No people, no musical instruments, no music stands in the foreground, no text, no logos, no UI elements.

```

### `base-loft-combo.jpg`

Model: `google/gemini-nano-banana-3`. Prompt-only combination of the evening composition and golden-hour style, with the music stand.

```text
Stylized 3D-rendered game menu background, modern mobile-game illustration quality, warm golden-hour lighting with rich textures and a softly painterly finish, horizontal 3:2 composition. A cozy student music loft in the evening. Low camera near waist height looking across a warm oak floor. On the left, a large industrial window lets low golden sunset light stream in, casting long warm shafts and soft window-frame shadows across the room; white-painted brick wall, a wooden desk with a warm desk lamp, laptop, mug and a few music sheets, floating shelves with books and trailing green plants, headphones resting on a wooden chair. The back wall is a warm vertical wood-slat feature wall with a tasteful arrangement of charcoal acoustic foam panels and wooden acoustic panels, a string of small warm fairy lights, and a couple of simple framed prints. Against the back wall, right of center, stands a black metal music stand holding open sheet music with visible staves, softly lit by the sunset and lamp glow. The right side of the foreground is still a clean, empty expanse of wooden floor in a warm pool of light, extending from the bottom edge up to about two-thirds of the image height, completely clear of furniture and objects, reserved as a stage for an instrument added later. The back wall and mid-ground are furnished enough that the room feels lived-in and not empty, while the foreground floor stays open. The left and center stay slightly calmer and darker so menu cards can sit on top. Shallow depth of field, palette of amber, honey wood, golden sunlight, cream brick and muted green plants. No people, no other musical instruments, no readable text, no logos, no UI elements.

```

### `base-loft-combo-refs.jpg`

Model: `google/gemini-nano-banana-3`. Input references: `base-loft-evening.jpg`, `base-loft-golden-hour.jpg`. Same prompt as `alt-muse-image-2.jpg`, used to compare models.

```text
Stylized 3D-rendered game menu background, modern mobile-game illustration quality, warm golden-hour lighting with rich textures and a softly painterly finish, horizontal 3:2 composition. A cozy student music loft in the evening. Low camera near waist height looking across a warm oak floor. On the left, a large industrial window lets low golden sunset light stream in, casting long warm shafts and soft window-frame shadows across the room; white-painted brick wall, a wooden desk with a warm desk lamp, laptop, mug and a few music sheets, floating shelves with books and trailing green plants, headphones resting on a wooden chair. The back wall is a warm vertical wood-slat feature wall with a tasteful arrangement of charcoal acoustic foam panels and wooden acoustic panels, and a couple of simple framed prints. Against the back wall, right of center, stands a black metal music stand holding open sheet music with visible staves, softly lit by the sunset and lamp glow. The right side of the foreground is still a clean, empty expanse of wooden floor in a warm pool of light, extending from the bottom edge up to about two-thirds of the image height, completely clear of furniture and objects, reserved as a stage for an instrument added later. The back wall and mid-ground are furnished enough that the room feels lived-in and not empty, while the foreground floor stays open. The left and center stay slightly calmer and darker so menu cards can sit on top. Shallow depth of field, palette of amber, honey wood, golden sunlight, cream brick and muted green plants. No people, no other musical instruments, no string lights, no fairy lights, no readable text, no logos, no UI elements.

```

### `baritone-sax-scale-b.jpg`

Model: `google/gemini-nano-banana-3`. Input reference: `alt-muse-image-2.jpg`. Discarded scale attempt (room props enlarged, sax still too large).

```text
Use the reference image as the same room and framing, but fix the scale of the room to match a hero baritone saxophone and keep the room feeling compact and human-sized rather than dollhouse-sized. Make all the room's furniture and wall features about 1.7 times larger relative to the instrument: the black music stand with open sheet music becomes a full-size stand roughly 80 percent as tall as the saxophone, its sheet music top near the saxophone top; the wooden chair, desk with lamp and laptop, headphones, potted plant, acoustic panels, framed music prints and the sunset window all appear correspondingly larger, with a lower ceiling and larger wall panels so the room feels intimate. Add a golden baritone saxophone resting upright on a sturdy black floor stand in the right foreground on the wooden floor, standing near the music stand and chair at a similar depth, not closer to the camera. The baritone saxophone is the hero: it occupies about 55 to 60 percent of the image height in the right foreground and is still the largest single object in the room, but it looks correctly proportioned to the full-size music stand (only slightly taller) and to the large chair. Eye-level camera, natural 50 mm lens perspective, no wide-angle distortion, matching golden sunset light and soft floor shadow and warm reflections on the brass. Keep the same cozy stylized 3D-rendered game art style and palette. No people, no other instruments, no readable text, no logos, no UI elements.

```

### `baritone-sax-scale-a3.jpg`

Model: `google/gemini-nano-banana-3`. Input reference: `baritone-sax-scale-a.jpg`. Alternative refinement; a2 was preferred.

```text
Refine this image while keeping the exact same composition, framing, camera angle, room, golden sunset lighting, stylized cozy 3D-rendered game-art style and palette. Adjust the baritone saxophone and music stand so their sizes look physically consistent. Make the black music stand with sheet music a tall full-size stand about 25 percent taller than now, its sheet music top just below the top of the saxophone. Make the baritone saxophone on its black floor stand slightly smaller, about 8 to 10 percent smaller on screen than now, and set it a bit further back on the floor so its stand feet rest near the same depth line as the music stand feet, just slightly in front, still the hero of the right foreground and still about 45 to 50 percent of the image height. Keep the saxophone's realistic golden-brass look, its three-quarter angle facing left, soft warm floor shadow and golden reflections. Add a little more breathing room between the saxophone and the chair/plant so the instrument stands clearly in the right foreground. Keep all room details unchanged: desk with laptop and lamp, chair with headphones, plant, acoustic panels, framed prints, window and walls. No people, no other instruments, no readable text, no logos, no UI elements.

```
### Model comparison (all use the prompt of `base-loft-combo-refs.jpg` above with both references)

- `alt-seedream-5-flash.jpg` — `bytedance-seed/seedream-5-0-flash`, `resolution: "1K"`
- `alt-qwen-image-3.png` — `qwen/qwen-image-3`, `resolution: "1K"`
- `alt-gpt-image-2.png` — `openai/gpt-image-2`, `quality: "medium"` (no `resolution` field)
- `alt-flux-3-1.jpg` — `black-forest-labs/flux-3-1-image`, `resolution: "1K"`, `quality: "high"`
- `alt-muse-image-2.jpg` — `meta/muse-image-2`, `resolution: "1K"` (chosen as the base)
