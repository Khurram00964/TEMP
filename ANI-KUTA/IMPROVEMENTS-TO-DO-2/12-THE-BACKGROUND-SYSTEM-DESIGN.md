# 12 — THE BACKGROUND SYSTEM (design first, round 188)

> The user's order (the v1.1.122 device report): the onboarding FIRST screen
> ("perfect colored-section backgrounds") vs every later screen ("bad").
> Settings → Appearance → General → inside the Display section, below
> "AMOLED black surfaces": a 3-option setting —
> **(1) Normal** (the current solid everywhere), **(2)** the onboarding-style
> colored background everywhere, adapted per screen, slightly randomized /
> shifted per screen with smooth transitions (home + details: mainly the top
> hero portion), **(3)** content-derived ambient colors like the home hero
> wash (library covers tinting the background, search, details, player, the
> other key places). Maintainable. Planned, not rushed.

## 0. The audit (what is painted today, and where)

| Fact | Where | Consequence |
|---|---|---|
| The welcome backdrop is a dark ground + two slow radial glows (the accent upper-right 20%, a warm ember lower-left 10%, 26s/19s orbits) | `OnboardingScreen.kt` `OnboardingWelcomeBackdrop` | This is the look to reproduce — 2–3 soft radial glows, a slow breathe, nothing else |
| 50 screens paint `.background(MaterialTheme.colorScheme.background)` themselves | `git grep -F 'colorScheme.background)'` (app settings ×22, extensions-settings ×12, browse, search, library, history, details, updates, cs-watch, MainActivity) | A root-level background alone would be COVERED — the screens must go see-through |
| `CollapsingHeader` paints `Surface(color = colorScheme.background)` | `core/designsystem/.../CollapsingHeader.kt:122` | A solid strip at the top of ~every settings/secondary screen |
| `ScrollBlurOverlay(backgroundColor = colorScheme.background)` ×30 | the settings screens + browse/search/library/details/history | A solid blur strip under pinned headers |
| `AnikutaTheme` builds the scheme (AMOLED swaps the backgrounds to black; a custom theme brings its own background) | `Theme.kt:133` | The base colour always comes from the scheme — the glows draw OVER it |
| `AppRoot`'s root `Box` is the one ancestor of every in-app screen | `MainActivity.kt:1192` | THE place for a single painter |
| `CoverColorExtractor(context, imageLoader).extract(url): Int?` (suspend, off-main) + `rememberCoverDominantColor` / the library's `rememberCoverAccentColor` | `core/designsystem/color` | Option 3's colour source already exists — nothing new to extract |
| The details page already derives a cover accent (`coverAccent`) + an adaptive scheme | `DetailsScreen.kt:865` | Option 3 reads it; no second pipeline |
| `SegmentedToggle` (a 3-slot segmented control) exists | `settings/SegmentedToggle.kt` | The setting's control — no new widget |
| The Display section's items: 3 AMOLED · 5 adaptive details · 6 adaptive player · 8 header blur | `AppearanceGeneralScreen.kt:118` | The anchors shift by one after the insert |

**The rule that came out of the audit:** ONE painter at the root, and every
screen asks the scheme for a `screenBackground` that is TRANSPARENT while an
ambient style is active. A screen that was never migrated stays opaque (the
safe default — nothing can end up unreadable by omission).

## 1. The model

```kotlin
enum class BackgroundStyle { NORMAL, AMBIENT, CONTENT }
```

* **NORMAL** — `screenBackground == background`. The app is byte-identical to
  today. The DEFAULT (an upgrade changes nothing until the user picks).
* **AMBIENT** — the accent-led glows of the welcome screen, on every screen.
* **CONTENT** — the same painter, but the glow COLOURS come from what is on
  screen (covers); until content colours exist it looks exactly like AMBIENT
  (never a flash of plain, never a spin).

### The inputs of the painter (one data class, pure functions)

```kotlin
data class AmbientParams(
    val style: BackgroundStyle,
    val seed: Int,            // the screen identity (hash of the nav key)
    val focus: AmbientFocus,  // FULL or TOP (home + details)
    val primary: Color,       // accent (AMBIENT) / the content colour (CONTENT)
    val secondary: Color,     // the ember / the second content colour
    val dark: Boolean,
)
```

* **seed → the variation.** Three hashed values pick (a) the primary glow's
  anchor along the upper edge (x ∈ 0.15..0.85), (b) the secondary's anchor
  along the lower edge, (c) the radii pair. Same screen → the same composition
  every time (stable, learnable); a different screen → a different composition
  ("slightly randomized / shifted per screen").
* **focus = TOP** (home, details): both glows live in the top ~45% of the
  screen at a stronger alpha, fading to the base colour below — the hero area
  is tinted, the lists stay calm. Everything else: FULL — the welcome
  screen's layout (accent upper, ember lower).
* **Light mode:** the base stays the light scheme background; the glows are
  the same hues at ~60% of the dark alpha (a tinted paper, not neon).
* **AMOLED:** the base stays pure black (the user's power choice is kept);
  the glows draw over it at the dark alpha.
* **A custom theme:** its custom background stays the base; the glows use the
  custom accent. (The custom palette wins the BASE, the style wins the GLOW.)
* **Reduced motion** (the system's animator scale 0): the drift is skipped,
  the glows are static.

### The motion (planned, three layers)

1. **The breathe** — the welcome screen's own 26s/19s sine orbits, ±5% of the
   size. ONE clock at the root, advanced by `withFrameNanos`, read ONLY in
   `drawBehind` (draw-phase invalidation only — zero recompositions, zero
   steady-state allocations: the brushes are rebuilt per frame from 3 colours,
   same as the welcome screen's accepted cost of two small brushes).
2. **The shift** — when the seed / focus / style changes, the new composition
   CROSSFADES in over 700ms (`Motion.DurationSharedFlight` + emphasized easing
   — the page settles early, the light keeps gliding), so navigating between
   two screens never pops.
3. **The content settle** — option 3's colours animate: the glow colours lerp
   to the new content colours over 600ms when a grid's covers resolve.

### The performance contract

* The painter is ONE node at the root. It is not composed at all in NORMAL.
* In NORMAL the `screenBackground` extension returns the scheme colour, so
  the 50 migrated `.background(...)` calls behave exactly as before.
* Nothing spins forever: the clock only runs while an ambient style is active;
  the extraction of a content colour has a 4s cap per URL and a failed or
  blank URL is simply skipped (the next cover in the list is tried).

## 2. The wiring (what goes where — the maintainable part)

| Piece | Home | Responsibility |
|---|---|---|
| `BackgroundStyle`, `LocalBackgroundStyle`, `ColorScheme.screenBackground` | `core/designsystem/theme/BackgroundStyle.kt` | The vocabulary + the ONE rule for see-through |
| `AmbientBackground(params)`, `AmbientParams.of(...)`, `AmbientFocus`, `AmbientContentState` + `LocalAmbientContent` + `AmbientContentBinder(urls)` | `core/designsystem/theme/AmbientBackground.kt` | The painter + the pure seed math + the content-colour plumbing |
| `backgroundStyle` state, `setBackgroundStyle`, key `background_style` | `app/.../settings/ThemePreferences.kt` | Persisted like AMOLED |
| `AppRoot` | `MainActivity.kt` | provides `LocalBackgroundStyle` + `LocalAmbientContent`; paints `AmbientBackground` in the root Box; derives the seed (the nav key) + the focus (home/details → TOP) |
| The setting row | `AppearanceGeneralScreen.kt` Display section, item 4, anchor `background_style` | `SegmentedToggle("Normal", "Ambient", "Content")`; a one-line caption that changes with the pick; the anchors after it shift +1 |
| The settings-search entry | `SettingsSearchIndex.kt` | "Background style" under Appearance |
| The 50 screens + the 30 blur overlays + `CollapsingHeader` | a scripted, grep-verified replace | `colorScheme.background` → `colorScheme.screenBackground` at the paint sites ONLY (luminance checks keep `background` — they must read the REAL colour) |

**Why children can't provide the content colour to the root:** a
`CompositionLocal` flows DOWN; the root sits ABOVE the screens. So the content
colour travels through a hoisted state holder: `AppRoot` remembers ONE
`AmbientContentState` (two `mutableStateOf` fields), provides it down; a
content screen WRITES it from a `DisposableEffect` (set on enter, clear on
leave — a stale colour can never outlive its screen).

## 3. Option 3 — where the content colour comes from

| Screen | Source | Fallback |
|---|---|---|
| Library | `AmbientContentBinder(the visible covers)` — the first two covers (of the first 6) that yield a swatch | the accent |
| Search results / CS category | the result grid's covers | the accent |
| Details | the existing `coverAccent` (already computed) | the accent |
| Home | the active hero slide's palette colour | the accent |
| Player | the player's cover colour (the adaptive-player pipeline's value) | the accent |
| History / updates / downloads / the catalog + genre grids | `AmbientContentBinder` on their lists | the accent |
| Settings, More, extensions, trackers, onboarding steps | none — the ambient look (option 2) | by design |

`AmbientContentBinder(urls: List<String?>)` lives in designsystem: it keeps a
small in-memory LRU (url → ARGB, 64 entries) around `CoverColorExtractor`, so
scrolling a grid never re-extracts; it re-binds only when the first 6 urls
change; it logs `Anikuta:Core:DesignSystem:Ambient` on every bind and every
skip.

## 4. What the user sees (the three picks)

* **Normal** — exactly today.
* **Ambient** — every screen gets a soft two-glow field tinted by the accent
  (and the welcome screen's warm ember), each screen's glows sitting somewhere
  slightly different; switching screens crossfades the field; home + details
  carry it at the top.
* **Content** — library: the covers on screen tint the field; search: the
  results tint it; details + player: the title's own colours; home: the active
  hero. Screens without content fall back to the ambient look.

## 5. The build order (each step a CI gate)

1. The vocabulary + the painter + the preference + the setting row + the
   AppRoot wiring + the migration. NORMAL default → a build gate proves
   nothing else moved.
2. The content binders (library, search, catalog grids, details, home, player).
3. The audit pass: every screen in the user's list opened in both AMBIENT and
   CONTENT — the checklist in §7.

## 6. The risks (named, with the answer)

| Risk | Answer |
|---|---|
| A transparent screen shows the PREVIOUS screen through during the nav crossfade | The root painter is BEHIND the whole nav container; a leaving screen fades out over the same field — there is nothing beneath to leak |
| Text over a glow loses contrast | The glows cap at 20% alpha (the welcome screen's own number); lists sit on the base colour outside the TOP focus |
| A dialog / sheet that used `background` goes transparent | The migration touches the SCREEN-ROOT paints (the 50 `.background(` roots + the blur overlays + the header); sheets and dialogs keep `background` — they must stay opaque |
| The player's black canvas | The player keeps its black video canvas; the field shows only in the non-video chrome (the loading state, the episode drawer) |
| Battery | One clock, draw-phase only, no steady-state allocations; NORMAL composes nothing |

## 7. The device checklist (the logical user flow)

1. Settings → Appearance → General → Display: a 3-way "Background style" sits right under AMOLED — Normal is selected after the update.
2. Pick **Ambient**: the settings screen itself takes the field immediately (no restart, no flicker).
3. Walk More → each settings subpage → back: the glows sit somewhere different per screen and CROSSFADE (no pop), the collapsing header is see-through (no solid strip).
4. Home: the tint is at the top, the rail and the rows stay calm; open a details page: the tint follows at the top.
5. Library, Search, History, Downloads, Trackers: the field is there; scrolling stays smooth (no stutter in the list).
6. Switch the accent palette (Lime → another): the glows recolour.
7. Turn AMOLED on: the base goes black, the glows remain.
8. Pick **Content**: Library — the covers on screen tint the field; scroll → the tint follows; Search → the results tint it; Details → the title's colour; Player → the title's colour in the loading state.
9. An empty library / a failed search: the field is the ambient look (no plain flash, no spinner).
10. Pick **Normal**: every screen is solid again — identical to before.
11. The onboarding later steps (a fresh install or "replay onboarding"): the field is behind "make it yours", details, player, notifications, download folder, restore backup.
12. Rotate / background-and-return: the field resumes where it paused (no leap), no crash in the settings search.

## 8. ROUND 189 - the v1.1.124 device report, and what changed (as built)

**The report:** the field looked good ONLY on the welcome screen. Settings,
genres, search, details, home all read "bad / broken": the blur at the top of
a scrolled page, the search page's top separate from its body, the home hero
"very strictly cut" at the bottom, Content mode "just used the same ambient
look". Ordered: on by default, the choice in the setup wizard, AMOLED locks it.

### The three real causes (none of them was the glow colours)

| Symptom | Cause | The fix |
|---|---|---|
| The "blur" at the top broke when scrolling | `ScrollBlurOverlay` is a GRADIENT SCRIM in the background colour, not a blur. Round 188 pointed it at `screenBackground`, which is TRANSPARENT under an ambient style - the scrim vanished and scrolled content ran into the header | A new token, `ColorScheme.headerScrim`: the field's OWN colour just under the top edge. The field is analytic (`AmbientSpec.colorAt` is the painter's formula), so the header scrim continues the field instead of cutting it. 44 scrim sites + `CollapsingHeader` |
| Search: top separate from the body | `SearchTopBar`'s Surface painted the opaque scheme background - never migrated | It wears `headerScrim` (the library header too) |
| Home hero: a hard line at the bottom | The wash covered its blurred art with the background colour at the last row. Under an ambient style that colour is transparent - the art was simply cut | The art now fades out ITSELF: a destination-in mask over an offscreen layer (`graphicsLayer { compositingStrategy = Offscreen }` + `drawWithContent`). Normal keeps the historical cover-up |
| Content mode = the ambient look | The round-188 memo cached a TIMED-OUT extraction as a permanent failure - one slow first load left the field on the accent forever | Only a definite "no swatch" is memoised; a timeout retries on the next bind; the lookups run in parallel; a content colour leads at 34% |

### The composition, reworked

The field is **top-anchored on every screen**: one wash hanging from above the
top edge (its horizontal anchor shifted by the screen's seed, radius 0.95-1.15
of the width), so it always reads as the same intentional surface under a
pinned header - never a blob stranded under a list row. FULL adds a quiet
second glow in the opposite bottom corner (the welcome screen's ember);
TOP (home + details) is the stronger hero-only variant. The motion is a 9s
strength breathe (the anchors do not drift - a pinned header's colour stays
exact) and the 700ms crossfade between screens.

### The rules that changed

- **AMBIENT is the default** (a fresh install and the setup wizard's later
  steps get the field).
- **AMOLED black wins:** while "AMOLED black surfaces" is on the style rests on
  Normal and the control ignores taps (its caption says why). The custom
  palette ignores AMOLED by design - there the pick still applies.
- **The setup wizard's theme step** carries a "Color backgrounds" row under
  the AMOLED row (the same glass row, parameterised).
- A mid-screen pinned zone passes its own height fraction to
  `ColorScheme.fieldColorAt(fractionY)`.

### Still not verifiable from here

The device look itself. The checklist in section 7 stands, with station 11 now
expected by default (the wizard's later steps carry the field).

## 9. ROUND 190 - the v1.1.125 device report: THE FIRST SCREEN IS THE REFERENCE

**The report:** the welcome screen is "perfect" - a near-black ground (about
#110B0D) with the accent glow upper right and the ember lower left. Every
other screen sat on the theme's lighter dark (about #161220), a "Material 3"
surface, so the field read as something else entirely. Ordered: by default
every screen looks like the first screen; the settings switch turns it off.

### What changed

| Piece | As built |
|---|---|
| The ground | `AnikutaTheme(ambientGround = ...)`: under an ambient style the DARK scheme's `background` becomes `AmbientGround` (0xFF120B0D - the welcome screen's own base). One base for every screen, header, scrim and top bar - no seams to chase. Normal keeps the theme's background; light mode keeps its light background; the custom palette keeps its own |
| The composition | `ambientSpec` = the welcome screen's geometry: the accent at about (0.78, 0.24), radius 0.55 of the width, 20%; the ember at about (0.18, 0.78), radius 0.48, 10%; each anchor shifted a little by the screen's seed; the slow drift is back (the header colour is a near match, not an exact one - the gradient is smooth enough that it does not read). TOP (home + details) keeps only the accent glow, stronger |
| The bug behind "a complete breaking point" | the field's description was provided by a CompositionLocal at the app root, which never reaches the SCREENS (they are siblings of the painter, not its children). `headerScrim` therefore fell back to the plain theme colour on every screen. It now travels through the hoisted `AmbientContentState.spec` |
| Details | the page keeps its cover accent but takes the app's ground as `background` / `surface` - its own page-tinted background was cutting the page in two |
| Airs today | the next release is a card: a primary tint + an accent outline (the node pulse stays); Settings > Home page > Airs today gets a "Show Airs today" switch (`home_airs_today_enabled`) |
| All genres | the AniList tags row returns UNDER the merged list while an AniList pool is selected |

### The one thing still not done

The welcome screen's ELEMENT styling (its glass feature rows) is not carried
to the other screens - only its ground and its light. That is a separate,
screen-by-screen design pass.

## 10. ROUND 191 - the v1.1.126 device report: THE BLOCKS + THE SEAMS

**The report:** the ground is right now; the ELEMENTS are not. The first
screen's three blocks (its glass, its transparency) must be learned and
applied across the whole app - the wizard's blocks, the back arrow, the Later
button, the bottom bar, the library's top buttons, the More rows. Every
header still read as a separate strip ("a distinct split"), on library,
search, More and details.

### The first screen's block recipe (measured from its code)

`OnboardingWelcomeDetailRow`: a Surface of white at 6%, a 1dp white-at-10%
hairline, radius 14; an icon tile of the accent at 18%.

### What changed

| Piece | As built |
|---|---|
| Every card | `AnikutaTheme`: under the ambient ground the scheme's card surfaces (`surfaceVariant`, `surfaceContainer`, `...High`, `...Highest`) become a white wash at 4-10% - the bottom bar, the More rows, the settings cards, the library buttons and every pill change TOGETHER, at the theme level. Normal keeps the opaque surfaces |
| The wizard | `glassPanel` / `glassBorder` (theme tokens = the recipe above; the opaque scheme surface under Normal, a black wash on a light background) on its glass panels, the back arrow and the Later button |
| The seams - the real cause | the field varies LEFT TO RIGHT (the glow sits upper right), so a header painted in ONE sampled colour can never match it: a flat patch always shows its edge. ROUNDS 189-190 both sampled a single colour |
| The seams - the fix | a `FieldProbe` paints the REAL field at a node's own place on screen (the painter's own formula, the node's window position). `Modifier.fieldFill()` puts it behind the collapsing header, the search top bar and the library header; `ScrollBlurOverlay` paints it and fades ITSELF out (a destination-in mask on an offscreen layer). Seamless by construction |
| The price, paid on purpose | the field is STATIC per screen now (it crossfades between screens). A moving field would make any painted copy drift out of match |
| Airs today | the pulsing glow on the time node is gone (the row's card from round 190 is the highlight; the pill takes a fixed wash); "Show Airs today" off hides the heading and the Schedule button too |

### Still open

- A pinned bar that paints neither `background` nor a card surface keeps its
  own colour (e.g. the bottom bar's active-pill `bgColor`) - report any that
  still read solid.
- The field does not drift continuously any more. If motion within a screen
  is wanted again, the probe must become per-frame exact first.

## 11. ROUND 192 - the v1.1.127 device report: REAL GLASS, NOT A WHITE WASH

**The report (with a screenshot of More):** the wizard's second step is now
perfect; the Later / Skip-for-now buttons are not; the Light/Dark toggle is
"very badly implemented"; LIGHT MODE is bad and its background should be
OFF-WHITE, never pure white; the setup sub-steps (details page, player page,
notifications) and their live previews do not look like the first screen;
pop-ups went "way too transparent" (a slightly blurred, mostly opaque
background is wanted); the bottom bar shows the content behind it clearly;
the library / search tops are split and their chips and fields read grey; the
More rows read "grayish whitish". Normal mode is fine.

### The mistake round 191 made

"The first screen's glass" was copied as a WHITE WASH (white at 4-10%). Over a
near-black ground a white wash is grey paint, and with no blur-behind it also
showed the content through sharply - including in pop-ups and sheets, which
became see-through.

### What round 192 does

| Piece | As built |
|---|---|
| The recipe | a panel is the GROUND tinted slightly lighter - dark mode: `AmbientGround` composited with white at 3-12%; LIGHT MODE: a warm OFF-WHITE ground (`0xFFF4F1EB`) composited with black at 2-8%. Opaque, so a bar hides what is behind it (that is what "frosted" looks like over a smooth field) |
| Where it lands | the theme's card surfaces (`surfaceVariant`, the four `surfaceContainer*`) - the bottom bar, the pop-ups, the sheets, the search field and its chips, the library buttons and the More rows all read it together |
| The wizard | `glassPanel` / `glassBorder` (the tokens) now wear the glass container; `glassRow` keeps a 40%-wash row (More) OPAQUE under an ambient style |
| The header position bug | a node's window position and the field's root-relative position differ where the window insets apply; the field painter now records its own origin and a probe subtracts it - the library's top read as a different colour than the list under it |
| Light mode | the off-white ground above; the glass is a light tint over it |

### Still open (named, not hidden)

- A true backdrop BLUR (the blur library's published files did not resolve on
  the mirror, so no new dependency was taken). An opaque ground-tinted panel
  is the stand-in; if a real blur is wanted, it needs a dependency decision.
- The wizard's Later / skip buttons: they were re-tokened but not re-laid-out.
- The details page's zoom viewer, the "Change folder" row, the light/dark
  toggle's own colours, and the search filter / popularity / recent rows were
  not individually re-styled - they inherit the theme glass only.

## 12. ROUND 196 - the frosted glass, rebuilt on a mechanism that renders

**The device report:** at the 0.92 tint the panels went **completely
transparent**. That is diagnostic: the blur library's effect never painted in
this composition, so the tint had no floor at all and the panels were holes.

**What was researched:** the library's published jar was inspected - its entry
points are `rememberHazeState` / `Modifier.hazeSource(state)` /
`Modifier.hazeEffect(state, style)` and the call shape matched what shipped.
With the effect not painting and no device logs to prove where it stops, the
decision is to stop depending on it for the fill.

**The new fill (as built), from the mechanism already proven on the device:**

1. **The exact background field** at the node's own place (`FieldProbe`, the
   root painter's own formula). This is opaque paint over whatever scrolls
   behind the panel - so a glass panel can never show the content behind it.
2. **The panel tint** (`tintAlpha = 0.88`) over it. The field's glow shows
   through by 12%, so the panel reads TRANSLUCENT against the background -
   which is the truth of the welcome screen's own blocks: they are a light wash
   over its near-black ground, revealing the ground.
3. **The first screen's hairline.**

No layer can be a hole (step 1 is opaque) and none can be dead flat (step 2
lets the glow through). Under NORMAL the fill is the exact historical colour.
The haze dependency remains in the tree for a future real-backdrop-blur pass
(it is not on this path).

**The honest limit:** what shows through a panel is the BACKGROUND, not the
content behind it. That is what makes the look stable on every screen - a
backdrop-blur would show the scrolled content, blurred, and the reports have
twice rejected anything that shows the content at all.
