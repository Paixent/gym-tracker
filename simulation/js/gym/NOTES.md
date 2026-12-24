# Gym picture: notes for the Kotlin port

Two code bases, same drawing idea:

- `look-gym/*.js`: the first version, renders the GIF and the stills with a slow, exact renderer.
- `sim/js/gym/*.js`: the module that runs live in the browser. **Port this one.** It is newer, faster, and has all 19 items, levels, rotations, walking, planning, build mode, renovation (12) and music (13).

File order for reading: `live.js` (meshes and renderer), `figure.js` + `parts.js` (body), `play.js` (exercise data to pose), `machines.js` + `rig.js` (moving machine parts), `walk.js`, `actor.js`, `dirt.js` + `room.js` + `reno.js`, `music.js`, `view.js`.

## 1. Coordinates and light

- Unit = 1 floor tile. Origin = back corner of the room, z up. x runs to the right and down on the screen, y to the left and down.
- Screen: `X = (x - y) * sqrt(3)/2 * k + ox`, `Y = ((x + y)/2 - z) * k + oy`, k = pixels per tile. Viewer direction `V = (1,1,1)/sqrt(3)`.
- These axes are left-handed on the screen. The side called "left" in the code (`g = 1`) is the right one anatomically. Harmless, because every body is symmetric, but do not "fix" it in one place only.
- Yaw in degrees: 0 = +x, 90 = +y, 45 = towards the viewer.
- Light `L = norm(-0.5, 0.34, 0.8)`. A surface is light from `n*L >= 0.6`, mid from `>= -0.12`, dark below. Three fills per material, no gradients on moving things.
- Material = `[light, mid, dark, outline?]`, in `look.js`, one table per style (`keller`, `clean`), both functions of the accent colour. Clothes come from `outfitMats()`. Dark cloth is lifted and gets a fourth tone (rim light) so that black trousers do not sink into the black floor.
- In Keller every item and the figure are multiplied by `dimOf(lamp, x, y)` (1 near the lamp, about .46 to .58 in the corners; the figure never below .84).
- Angles of arms (`arm: [flex, abduct, elbow]`) are measured against the vertical of the room, not against the torso. 0 = hanging down, also when the body is bent forward.

## 2. Solids and renderer (`live.js`)

Everything is a convex solid. `Builder` (engine.js) makes boxes, prisms, rods, spheres and lofts; `toMesh()` turns them once into a `Mesh`: vertices, normals, faces, neighbour face per edge, up to three directions for the ordering test, optional segment (axis), decals (small polygons on the surface).

`Part` = mesh + transform: `set(u, w, d, origin, stretch)` or `along(a, b)`. Per frame and part:

1. `update`: transform vertices, project, mark visible faces, trace the silhouette through the edges between visible and hidden faces.
2. `outline`: silhouette moved outwards by half a line width, filled with the outline colour. No strokes.
3. `paint`: silhouette in dark, then the region `n*L >= MID` in mid, then `>= LIGHT` in light, then rim, then decals. The border of a tone is interpolated along the edges, so a 12 sided cylinder has smooth tone borders. That is what keeps the number of polygons low.

`chain`: parts with the same chain name (upper and lower arm, chest and belly) get their outlines first and their fills afterwards, so no line shows at the joint.

Shadows: hull of the part projected from the lamp (Keller) or along the light (Clean), all in one path, filled once with one alpha. Otherwise overlapping shadows would get darker.

### Order

`sort()` compares every pair that overlaps on the screen (separating lines of the silhouettes first, it is cheap) and sorts topologically.

- `rule(a, b)` decides joints and grips by name (hand over grip, upper arm against forearm at the elbow, and so on). Port this list exactly; it was built from pictures that were wrong.
- `front(a, b)` tries the directions of both solids, their cross products, and the shortest line between the axes as separating planes and takes the widest gap.
- `rigid(a, b)`: for two parts of machines the result is kept until they move against each other. Same picture (528 frames compared, at most 6 pixels differ), and saves about a third of the frame time at the lat pulldown and the cables (2.4 to 1.5 ms), a tenth at the leg press.
- Cycles are possible (0 to 3 in some frames). The nearest-to-the-back part is then taken. I have not seen a visible fault from it.

### Which items take part in the sort (`view.js classify()`)

Items are baked to one bitmap each. While somebody is in the room every item gets one of four kinds per frame:

- FREE: does not touch the figure on the screen, drawn as bitmap.
- BACK / FRONT: overlaps on the screen, but the footprint is clearly behind / in front: bitmap before / after the figure.
- MIXED: the figure stands in the footprint or uses it: bitmap of the fixed parts first, then those fixed parts that can be in front, the moving parts and the body in one sort.

Items keep their own order among each other: whatever covers a FRONT item also goes to the front, and a FRONT item that has to lie under a MIXED or BACK item becomes MIXED. Without this rule the mat was painted over the treadmill.

Frame: room bitmap, door leaf, shadow of the figure, items BACK and FREE with the bitmaps of MIXED, live list, items FRONT, lamp.

## 3. Figure

Local pose frame `[forward, side, up]`, origin on the floor under the hips. Pose = hips, `lean` (direction hips to shoulders), `bend` (extra rounding), `twist`, `head`, foot and hand targets. Knees and elbows come from two bone IK with a pole direction. `solve()` returns the joints, `Figure.pose()` moves 22 to 25 parts.

Bone lengths in tiles before `size`:

| | mann | frau |
|---|---|---|
| size | 1 | 0.95 |
| hip, half width | .114 | .112 |
| spine lower / upper | .26 / .34 | .26 / .34 |
| shoulder, half width | .28 | .236 |
| upper arm / forearm | .36 / .38 | .36 / .38 |
| thigh / shin | .44 / .44 | .44 / .44 |
| ankle height | .10 | .10 |
| foot scale | 1.04 | .92 |

Neck joint .05 above the shoulder centre, head centre .10 along the spine plus .17 along the head direction, hip height standing .965. All radii (pelvis, belly, chest, arms, legs) are ring tables `[height, half depth, half width, shift forward]` in `BODIES` in `figure.js`; copy them as they are.

- Exercise data is written once for size 1. Free poses scale from the floor, seated or lying ones from the support height `z0`, hands on fixed machine grips are given as points in item space. So there is no second data set for the woman.
- Long trousers: thigh and shin in trouser material, ends of the shin flat (hem). Short: trouser leg over the upper 66 % of the thigh, skin below.
- Pony tail: two capsules that follow the head position 90 ms ago (`lag`). Pass `dt = 0` for a still.

## 4. Exercises (`exercises.js`, `play.js`)

Data only. `keys: [[phase, {what changes}], ...]` or a function `f(phase)`; `sd: {1: .., -1: ..}` for one side, `alt` = the other side runs shifted by that phase, `flow` = spline through the keys without stops, otherwise ease in and out per key. `item` = place, `need` = where the weights come from, `at` = where the figure stands before it starts, `mid` = poses on the way in, `unrack` / `floorBar` = how the bar is taken up, `long` = seconds without repetitions, `cross` = cable goes to the far hand, `route` = carry walk.

`hold`: `db` two dumbbells, `one` one with both hands, `goblet`, `kb` / `kbg` / `kb1` kettlebell with two hands / at the chest / one hand, `bar` in the hands, `back` bar on the shoulders, `rope`, `handles`, `gloves`, `skip`, `cup`.

The machine follows the body, never the other way round: `rig.drive()` puts the bar between the hands, the sled under the feet, the cable to the grip, the weight stack up by the pulled length.

`match.js` maps catalogue ids and German names to animations by an ordered list of regular expressions (all 361 catalogue exercises find one). First match wins, so the order of the list matters. When the wanted item is missing it falls back to similar ones, then to the equipment, then to anything that is possible.

All 89 animations. Polygons / parts = most in one frame in the full level 5 room, everything that is sorted live. Rating: A = I would ship it, B = correct but with the named weakness. My own judgement from frames, not a check by a trainer.

| id | name | place | in the hands | cycle s | polygons / parts | rating |
|---|---|---|---|---|---|---|
| brustpresse | Brustpresse | brustpresse | - | 3 | 253/43 | A |
| latzug | Latzug | latzug | bar | 2.8 | 300/56 | A |
| latzug_eng | Latzug mit engem Griff | latzug | bar | 2.8 | 299/56 | A |
| beinpresse | Beinpresse | beinpresse | - | 3 | 273/38 | A |
| laufband | Laufen auf dem Laufband | laufband | - | 0.67 | 134/30 | A |
| gehen | Gehen auf dem Laufband | laufband | - | 1.12 | 135/30 | A |
| spinning | Spinning | spinning_rad | - | 0.72 | 197/38 | A |
| rudergeraet | Rudern am Gerät | rudergeraet | bar | 2 | 139/27 | A |
| kniebeuge | Kniebeuge mit Langhantel | power_rack | back | 3 | 285/42 | A |
| klimmzug | Klimmzug | power_rack | - | 2.8 | 272/40 | A |
| front_rack | Frontkniebeuge im Rack | power_rack | bar | 3 | 278/41 | A |
| schulter_rack | Schulterdrücken im Rack | power_rack | bar | 2.5 | 267/40 | A |
| good_morning | Good Morning | power_rack | back | 3 | 285/42 | A |
| waden_rack | Wadenheben mit Langhantel | power_rack | back | 1.9 | 262/39 | B: correct, but the movement is small |
| bankdruecken_kh | Bankdrücken mit Kurzhanteln | flachbank | db | 3 | 300/48 | A |
| bankdruecken | Bankdrücken | flachbank | bar | 3 | 175/32 | A |
| fliegende | Fliegende auf der Bank | flachbank | db | 3.2 | 304/48 | A |
| pullover | Überzüge auf der Bank | flachbank | one | 3 | 281/45 | A |
| curl_sitzend | Curls im Sitzen | flachbank | db | 2.4 | 312/50 | A |
| schulter_sitzend | Schulterdrücken im Sitzen | flachbank | db | 2.2 | 311/50 | A |
| dips | Dips an der Bank | flachbank | - | 2 | - | A, only when a place beside the bench is free |
| bulgarisch | Bulgarische Kniebeuge | flachbank | db | 2.8 | 317/50 | A, needs a free place behind the end of the bench |
| kreuzheben | Kreuzheben | langhantel | bar | 3.2 | 164/33 | A |
| rudern_lh | Langhantelrudern | langhantel | bar | 2.2 | 161/33 | A |
| curl_lh | Langhantelcurl | langhantel | bar | 2.2 | 164/33 | A |
| schulter_lh | Schulterdrücken mit Langhantel | langhantel | bar | 2.4 | 161/33 | A |
| rdl_lh | Rumänisches Kreuzheben (Langhantel) | langhantel | bar | 2.8 | 163/33 | A |
| sumo_lh | Sumo-Kreuzheben | langhantel | bar | 3 | 164/33 | A |
| front_lh | Frontkniebeuge | langhantel | bar | 3 | 159/33 | A |
| aufrecht_lh | Aufrechtes Rudern (Langhantel) | langhantel | bar | 2.2 | 161/33 | A |
| thruster_lh | Thruster (Langhantel) | langhantel | bar | 3 | 161/33 | A |
| trizeps_lh | French Press im Stehen | langhantel | bar | 2.4 | 163/33 | A |
| umsetzen | Umsetzen | langhantel | bar | 4 | 162/33 | A |
| push_press | Push Press | langhantel | bar | 2.6 | 162/33 | A |
| bizepscurl | Bizepscurl | free, from kurzhanteln or hantelregal | db | 2 | 136/28 | A |
| hammercurl | Hammercurl | free, from kurzhanteln or hantelregal | db | 2.2 | 130/28 | A |
| seitheben | Seitheben | free, from kurzhanteln or hantelregal | db | 2 | 137/28 | A |
| schulterdruecken | Schulterdrücken | free, from kurzhanteln or hantelregal | db | 2 | 131/28 | A |
| rudern | Rudern vorgebeugt | free, from kurzhanteln or hantelregal | db | 2 | 130/28 | A |
| goblet | Goblet-Kniebeuge | free, from kurzhanteln or hantelregal | goblet | 3 | 112/25 | A |
| frontheben | Frontheben | free, from kurzhanteln or hantelregal | db | 2.6 | 138/28 | A |
| reverse_fly | Reverse Flys | free, from kurzhanteln or hantelregal | db | 2.4 | 138/28 | B: elbows stand higher than the hands |
| arnold | Arnold Press | free, from kurzhanteln or hantelregal | db | 2.8 | 135/28 | A |
| trizeps_kopf | Trizepsstrecken über Kopf | free, from kurzhanteln or hantelregal | one | 2.2 | 113/25 | A |
| kickback | Trizeps-Kickback | free, from kurzhanteln or hantelregal | db | 2 | 129/28 | A |
| ausfallschritt | Ausfallschritte | free, from kurzhanteln or hantelregal | db | 4 | 130/28 | A |
| rdl | Rumänisches Kreuzheben | free, from kurzhanteln or hantelregal | db | 2.8 | 133/28 | A |
| wadenheben | Wadenheben | free, from kurzhanteln or hantelregal | db | 1.8 | 129/28 | B: correct, but the movement is small |
| thruster | Thruster | free, from kurzhanteln or hantelregal | db | 2.8 | 138/28 | A |
| sumo | Sumo-Kniebeuge | free, from kurzhanteln or hantelregal | one | 2.8 | 112/25 | A |
| aufrecht | Aufrechtes Rudern | free, from kurzhanteln or hantelregal | db | 2.2 | 135/28 | A |
| kniebeuge_kh | Kniebeuge mit Kurzhanteln | free, from kurzhanteln or hantelregal | db | 2.8 | 132/28 | A |
| ausfall_seite | Seitliche Ausfallschritte | free, from kurzhanteln or hantelregal | goblet | 4.4 | 112/25 | A |
| farmers | Farmer’s Walk | free, from kurzhanteln or hantelregal | db | 1 | 515/89 | A, a carry route without a fixed place |
| boxsprung | Boxsprung | sprungbox | - | 3.6 | 614/91 | B: arms swing fast at take-off |
| stepup | Step-up | sprungbox | - | 2.6 | 96/22 | A |
| liegestuetz_box | Liegestütz an der Box | sprungbox | - | 2.1 | 91/22 | A |
| kb_swing | Kettlebell-Swing | free, from kettlebells | kb | 1.5 | 125/27 | A |
| kb_goblet | Kettlebell-Kniebeuge | free, from kettlebells | kbg | 3 | 120/27 | A |
| kb_heben | Kettlebell-Kreuzheben | free, from kettlebells | kb | 2.8 | 122/27 | A |
| kb_press | Kettlebell-Drücken | free, from kettlebells | kb1 | 2.6 | 122/27 | A |
| kb_rudern | Kettlebell-Rudern | free, from kettlebells | kb1 | 2 | 123/27 | A |
| kb_halo | Kettlebell-Halo | free, from kettlebells | kb | 3 | 123/27 | B: the ball is behind head and arms for half of the round |
| trizeps_kabel | Trizepsdrücken am Kabel | kabelzug | rope | 2 | 294/60 | A |
| kabel_fliegende | Fliegende am Kabelzug | kabelzug | handles | 2.6 | 282/58 | B: seen from behind in two rotations |
| facepull | Face Pull | kabelzug | rope | 2 | 291/60 | B: seen from behind in two rotations |
| kabel_curl | Bizepscurl am Kabel | kabelzug | rope | 2.1 | 294/60 | A |
| kabel_rudern | Rudern am Kabel | kabelzug | rope | 2.1 | 293/60 | B: seen from behind in two rotations, the rope is hidden |
| holzhacker | Holzhacker am Kabel | kabelzug | rope | 2.6 | 287/60 | A |
| kabel_seitheben | Seitheben am Kabel | kabelzug | handles | 2.2 | 282/58 | A |
| crossover | Crossover von unten | kabelzug | handles | 2.6 | 279/58 | B: seen from behind in two rotations |
| crunch | Crunch | matte | - | 2 | 93/22 | A |
| liegestuetz | Liegestütz | matte | - | 2.2 | 96/22 | A |
| plank | Unterarmstütz | matte | - | 3.2 | 91/22 | A |
| bruecke | Beckenheben | matte | - | 2.2 | 93/22 | A |
| russian_twist | Russian Twist | matte | - | 1.9 | 91/22 | A |
| beinheben | Beinheben | matte | - | 2.8 | 102/22 | A |
| bergsteiger | Mountain Climbers | matte | - | 0.84 | 107/24 | A |
| superman | Superman | matte | - | 2.6 | 261/42 | B: elbows stay bent |
| schattenboxen | Schattenboxen | boxring | gloves | 1.9 | 112/26 | A |
| haken | Haken und Aufwärtshaken | boxring | gloves | 2.2 | 112/26 | B: reads well large, small at normal zoom |
| ausweichen | Ausweichen und Abtauchen | boxring | gloves | 1.9 | 114/26 | A |
| beinarbeit | Beinarbeit | boxring | gloves | 3.2 | 137/29 | B: reads well large, small at normal zoom |
| seilspringen | Seilspringen | boxring | skip | 0.6 | 165/36 | A |
| trinken | Trinkpause | wasserspender | cup | 7 | 102/24 | A |
| hampelmann | Hampelmann | free | - | 1 | 187/38 | A |
| armkreisen | Armkreisen | free | - | 1.4 | 184/37 | A |
| dehnen | Dehnen | free | - | 5 | 94/22 | A |
| kniebeuge_frei | Kniebeuge ohne Gewicht | free | - | 2.6 | 94/22 | A |

(farmers and boxsprung are high because the room of this test is packed: several neighbours are MIXED. Alone the box jump has about 120.)

## 5. Walking (`walk.js`)

Footprints are planned first and stay fixed in the room, the hips glide over them, legs follow by IK. Nothing can slide. One step = .43 s, step length .74 tiles, 20 % with both feet on the floor. Turns of more than 50 degrees on the spot get extra steps of at most 62 degrees.

- Body direction and foot directions are counted continuously (`plan.turn(t)`), never wrapped to +-180. Wrapped angles made a knee flip for one frame.
- Hip height is a chain of blends over the ground heights of the steps, going up early and down late. Needed for the stairs of the ring and the treadmill.
- When getting on a machine (`mountW`) feet go one after the other and are pulled along if the leg would get too long.

Ways: A* on a quarter tile grid with .27 clearance around the solid boxes of the items (`SOLID` in `gym.js`, smaller than the footprint), then pulled straight and rounded.

## 6. What the figure does (`actor.js`)

A queue of segments `{ n seconds, f(t) -> state }`. Empty queue = `plan()`: choose exercises, try them in order, `perform()` builds: fetch weights, walk, get in, sets with short breaks, get out, put weights back. A change of the training shortens the running repetition at most. A change of the furniture resets the figure to the nearest free place.

Build mode checks (`checkPlace`): `ok`, `aussen` (outside), `belegt` (occupied), `tuer` (blocks the cell at the door), `weg` (something would no longer be reachable). `findPlace` / `placeAll` find free places.

## 7. Room and baking

Room sizes per level: 5x5, 6x6, 7x7, 8x8, 10x9, 12x11. Walls 3.1 high, door .9 x 2.04 in the left wall, the cell in front stays free.

- The room is a polygon list, drawn once into a bitmap: base (walls, floor, dirt), then shadows of all items, then `late` (light pool and darkness: 2 radial gradients, Keller only). In Compose: `RadialGradient` with a matrix scaled .577 vertically.
- Clean has no gradient at all.
- Static polygons, all wall and floor kinds and sizes: Keller 2669 to 3738, Clean 261 to 1122. Building them takes at most 98 ms once.
- Item bitmaps: 5 to 448 polygons each. Baked when item, level, rotation, brightness or zoom change.
- Zoom: the small bitmap is stretched while fingers move; about 500 polygons per slice are drawn afterwards into a sharp bitmap of the visible part, at most 5 ms per frame.
- Zoom range: whole room to max(2.4 x fit, 92 dp per tile), 18 % soft overshoot.

## 8. Numbers

Measured with Playwright (Chromium, 390x844 at 2x, desktop CPU, level 5 room with all 18 items), scripting per frame including drawing calls, not GPU time:

| | median | 95 % | max |
|---|---|---|---|
| Keller, 12 kinds of exercise | 1.3 ms | 2.3 ms | 5.5 ms |
| Clean, same | 1.3 ms | 2.2 ms | 7.4 ms |
| worst station, leg press, Keller | 2.0 to 2.3 ms | 3.5 ms | |

- First picture of the full room 27 to 82 ms once.
- Nobody in the room and nothing moving: 0 frames.
- Not measured on a phone. A phone is clearly slower than this machine, so 2 ms here can become 6 to 10 ms there. That is a guess, measure early on a real device.

Checks that ran: random rooms, levels, bodies, trainings and changes in the middle (140 rooms, about 580,000 frames: no error, nobody stuck, nobody walks through equipment); all animations with both bodies for jumps and reach; touch and mouse; fast split against sorting everything (up to about 280 scattered edge pixels differ).

## 9. Warnings for Kotlin

1. No allocation per frame. The JavaScript still makes small arrays in `solve()`, `toWorld()`, `rig.pose()`. In Kotlin use reused `FloatArray`s there, or the garbage collector shows as jerks.
2. One `Path` per draw call, reused with `rewind()`. Fill type non zero. Anti alias on.
3. Draw the figure and machines on a `Canvas` from one frame clock (`withFrameNanos`), never one composable per part, and do not let the pose be Compose state that recomposes the screen.
4. Clip at the door per part and including its outline, otherwise the outline is painted over the wall.
5. Decals are drawn on convex parts and only when their face is visible (`n*V > .02`), no depth test.
6. Regular expressions in `match.js` use a lookbehind. Java supports it.
7. `BAR0`, `ACCESS`, `SOLID` and the `at` values belong together with the item geometry in `objects.js`. Changing a machine means changing all four.
8. The random numbers for dirt come from a seeded generator (`seed()` in engine.js). Use the same one, or the walls look different from the simulation.
9. Pause when the screen is not visible, and offer a still picture when the system setting "remove animations" is on. The module only has `pause()` / `resume()`.

## 10. Known limits

- At normal zoom on a phone the figure is only about 40 dp high in the level 5 room (19 dp per tile, body about 2 tiles). Fine movements (calf raises, hooks) are hardly visible there without zooming in.
- The camera never turns. At machines against a wall the figure can be seen from behind, and then the hands are hidden.
- Two items packed directly side by side leave no way between them. The figure then uses other things; `checkPlace` prevents it only in build mode.
- Only one figure at a time.
- With a packed room the live list can reach about 600 polygons (target was 250). The frame time still stayed below 4 ms in 95 % of the frames.
- Hands are simple blocks without fingers, faces have no features.

## 11. Module interface (web)

`createGymView(canvas, { onEvent })` returns `setState, setStyle, setAccent, setLook, setTraining, setMusic, setMode, select, rotateSelected, resize, pause, resume, destroy, resetCamera`. Also exported: `drawFigurePreview, GYM_ITEMS, FLOORS, WALLS, FLOORINGS, RENOVATIONS, ANIMATIONS, findPlace, placeAll, checkPlace, footprint`.

Nothing is built before the first `setState`; `setStyle`, `setAccent` and `setLook` may come earlier. The door sits near the end of the left wall, so it moves when the floor grows: check the items with `checkPlace` after an upgrade.

Events: `tapItem { id }`, `select { id }`, `move { id, cell, rotation }` (build mode, only for valid places), and `stationChanged { itemId, nameDe, exerciseId, exerciseDe }`; at a warm-up without an item `itemId` is null and `nameDe` is "Aufwärmen". `WALLS` and `FLOORINGS` carry `colors` (Keller) and `colorsClean` for the shop swatches. `test.html` shows everything alone.

## 12. Renovation (`reno.js`, `dirt.js`)

`gym.renovated: string[]` in the state lists the finished jobs. Field missing = everything finished = the old Keller, pixel for pixel. `RENOVATIONS` is the shop table (order, German texts, prices). `clean` only unlocks the style in the shop; the Clean style never shows open jobs.

`openJobs(gym)` goes into `buildRoom(..., open)`. Each open job replaces or covers exactly one part:

| job | where it is drawn |
|---|---|
| waende | `ruinWall`: bricks only inside the holes, then plaster as one path with holes (holes run the other way round, non zero winding, holes must not overlap), scribbles. Crumbs on the floor |
| boden | `ruinFloor`, `ruinEdge` |
| schimmel | `wallMould`, `floorMould`, on top of wall and floor |
| rohr | rusty material for the pipe, `rustRuns`; bucket and puddle are decor; the drop is live |
| fenster | `boardedWindow` instead of pane and bars |
| tuer | `oldDoor` + `DOOR_TILT` in `drawDoor`, rusty frame |
| muell | decor along the two back walls, `webs` |
| licht | weaker, warmer gradients, `lamp.f = .86` in `dimOf`, `bareBulb` instead of the lamp |

- The painter of the chosen wall or floor still runs, into an empty function, when it is covered. That way the random numbers stay in step and the rest of the dirt does not jump when the job is done. Everything new has its own seeds.
- Decor = polygon lists with a box on the floor. They are painted into the room bitmap in `finish()` (base, decor, shadows, late), and a piece is left out when an item stands in its box. So decor never blocks a cell or a way. The bucket stands under the first free leak (y = 2.1, 4.3, ...); if none is free there is no drop.
- Flicker: `flicker(t)` gives the brightness, two soft dips in 1.1 s, then 1.5 to 9 s of rest. One flat dark layer over the room (at most 16 %) plus the alpha of the glow.
- Change while the view is open: the old room bitmaps fade for .5 s, dust circles rise for .62 s, door and lamp swap under the dust. Never at the first `setState`. A view that is created again after the purchase shows no transition, so keep the view alive and call `setState`.
- "Reduce motion": no flicker, no drop, no dust, only the fade.

## 13. Music (`music.js`, `SOUND` in `objects.js`)

Item `musikanlage`, 2 x 1, front = +y, four levels on the same tiles. No `ACCESS` entry, so nobody trains there and it is never a target. `setMusic({ playing, bpm })`: bpm is optional (112), limited to 50 to 200, and may change while playing without a jump.

- `SOUND[level]` is the single table for membranes, lamps and the places where notes rise. `musikanlage()` draws them at rest into the item bitmap, `soundOf()` projects the visible ones once per placement, `drawCones()` paints only these over the bitmap, right after the item in the item order. So things in front cover them.
- Seen from behind there are no membranes, only notes.
- `drawLight` (level 4): one glow bitmap drawn twice on the floor, clipped to the floor, under the items.
- "Reduce motion": lamps on, two or three still notes, no frames.

### Frames without anybody in the room

`kick()` = full picture, `kick(true)` = only small things moved. `ambient()` returns the areas that move (speakers, drop) or the time until something happens. Then `drawPart()` clips to these areas and runs the normal `draw()`, items outside are skipped (`sees()`), about 30 pictures per second. Between two drops or flickers there is a timer and no frame at all. In Compose: put these parts on their own layer (`graphicsLayer`) with their own clock instead of clipping.
