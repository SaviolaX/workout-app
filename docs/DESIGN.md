# Design and localization

Status: the next release targets the owner's Pulse prototype. Programs is the first native screen under visual review; the remaining screens follow after owner acceptance.

The Programs preview uses Pulse's graphite and lime dark palette and pale green light palette through the shared Material 3 theme. System/light/dark modes remain available. Manrope and Space Grotesk are bundled from the [Google Fonts OFL collection](https://github.com/google/fonts/tree/main/ofl); license notices ship under `assets/licenses`. Ukrainian headings use Manrope because Space Grotesk lacks Ukrainian coverage. AppCompat applies per-app locales; Android 13+ owns language persistence.

## Structure

- Home: an interrupted session opens recovery first. Otherwise Home offers one-tap start for the most recently trained available program, falling back to the first runnable saved program. A Monday–Sunday chart and totals distinguish full and partial activity; up to three other recent programs and All programs follow.
- Programs: the saved program list supports creation, editing, duplication, deletion and start. The New program button is available even when the list is empty.
  Each numbered card shows its name, rounds and start countdown. Start and Details are directly accessible. Details previews the saved exercise order, targets, sets, rest, optional weight and rounds. Start and Edit act on that program; previewing it does not create a session. The three-dot menu holds editing, duplication, reordering and deletion; deleting requires confirmation.
  The editor separates program settings from numbered exercise rows. Entries start collapsed; tap a row to reveal its settings and actions, tap again to collapse, or tap another row to switch. Collapsing preserves edits. When creating or editing a program, Add exercise opens a searchable list with a thumbnail, name, metadata and trailing Add button per row. Add appends the movement and keeps the picker open; Added indicates an existing draft entry. Done shows the total entry count. Done, Close and Back retain additions in the draft. Tapping the row itself adds one entry and returns to the editor. Only Save persists the program.
- Exercises: searchable, filtered local list with expandable details and personal exercise editing.
- Training: focused full-screen session with phase label, large remaining time or target reps, static exercise media, sets/round position, next exercise, and accessible pause/skip/end controls. Rep confirmation may show editable actual count/weight. The work card leads with the current exercise and remaining seconds or repetition target. The rest card pairs remaining seconds with the next exercise. Preparation, timed work and rest use a remaining-time ring. Pause/resume and Skip stay at the bottom while the exercise, inputs and set details scroll; each new phase or set starts at the top. Cancellation is explicit and confirms intent.
  The final screen shows the session outcome, program name, finish date, elapsed time from start to finish and percentage of planned sets completed. Below the counts, the scrollable list follows workout order across rounds and distinguishes completed, skipped and unrecorded sets (including a set stopped mid-work). Home stays visible; Statistics appears beside it only after at least one completed set.
- Statistics shows all-time totals, a seven-day chart of completed workouts by saved local date, and exercise trends. Today is highlighted. History opens the calendar; each session card shows its saved program name, outcome, local timestamp and elapsed duration. The same duration appears in the session detail above the individual set cards.
- Settings: scrolling cards separate theme, language, workout signals, local backup and application updates. Signal switches appear at the end of each labeled row. Backup explains where the data lives; Updates displays the installed version in a badge. Program and personal exercise editors share the rounded form cards and lime Save action.

The bottom bar has Home, Programs, Exercises, Statistics and Settings. Programs resumes an open editor draft. Home → All programs opens the list without clearing that draft. Replacing a modified draft requires confirmation. The workout player stays full-screen.

In the program editor, Back and Cancel return to the program list. A modified draft asks whether to continue editing or discard changes; an unchanged draft closes immediately.

Navigation should be predictable; back from active session must not silently stop it. Keep active session reachable and avoid unnecessary decorative elements, marketing, empty badges or repeated titles. Show honest empty/validation/error states. In prototype, unavailable features can be omitted rather than inert buttons; scaffold navigation only where task scope requires it.

History’s calendar groups sessions by the local date recorded at workout start, even after travel. Month and weekday labels and the first day of the week follow the active locale. Marked dates have a dot and a spoken workout indicator. History opens on the current month even when empty. Selecting a day filters the list alongside program and outcome; choosing All dates restores the full date range. Returning from a session preserves the filters and list position.

History → Progress covers all recorded sessions independently of the list filters. The workout count includes only completed sessions; work time includes measured exercise time even on skipped sets and in partial sessions, excluding rest. Choose an exercise to compare completed sets by session. Bars share a scale within that exercise. Each row shows measured work time and any confirmed reps and maximum recorded weight; opening the session shows individual sets and targets.

## Visual system

The adaptive launcher icon is an original vector kettlebell in Pulse lime on graphite. The pulse cutout stays visible when a launcher applies its own monochrome palette or mask.

On develop, dark mode uses navy `#123458` for the page and `#193C5F` for cards and bottom navigation. Teal `#4E8D9C` outlines surfaces and marks inactive navigation icons and the countdown track. Amber `#EAB76D` highlights actions, progress and the selected day. Pale `#EDF7BD` emphasizes headings and timer digits; body text stays neutral. In both themes the calendar grid matches the page background, and a dot marks dates with recorded workouts. The light palette is unchanged.

Program details open over their source lists in expanded bottom sheets; the builder picker uses the same header and dismissal behavior. Catalog queries and filters survive tab switches. Cancelling deletion from a program sheet restores that sheet. The entries scroll above the fixed Start and Edit actions; Close and system Back reveal the list at its previous position.

In the Pulse shell, the fourth tab is Statistics. It opens the progress summary directly; History opens the calendar and filters. Back from the calendar returns to Statistics.

Use the owner's clickable browser prototype as a visual reference for layout, navigation and control placement in native Compose screens. Its demo programs, settings, repetition timing and completion rules do not define Android behavior; the requirements and workout engine remain authoritative.

The exercise library lists illustrated rows with wrapping names, category and equipment. Tap a row to reveal its larger illustration, instructions, tracking modes and (for personal exercises) Edit. One row opens at a time; tap again or use Back to collapse. Search and filters show a result count, with a reset action when nothing matches.

Use Material 3 semantic color roles and centrally managed typography, spacing, shapes and iconography. Compose theme provides light/dark/system mode; use a single coherent palette for first version (proposed neutral charcoal/slate with teal accent, subject to owner preference). No arbitrary hard-coded colors or duplicated typography inside screens. Theme customization later should change token values, not copy UI. Ensure phase state uses text/icons as well as color. Prefer clear contrast and large controls (at least standard Android touch-target guidance), readable numeric timer and scaling at larger font sizes. Dynamic color and alternative accents may be added later.

## Localization

Settings shows the installed version, manual check and persisted automatic check preferences. A successful check with release metadata shows the latest stable version and notes. For a newer release, Download shows the received percentage, then verification status. Cancel stops the transfer; after cancellation or failure, Retry starts from the beginning. Install is a separate action available only after verification. Transfers are scoped to the visible update controls; leaving them cancels an unfinished download. All controls use the current theme and English/Ukrainian resources.

English default/fallback and Ukrainian (uk) translation from first UI implementation. Use Android string/plural resources and locale-aware formatting. Keep user-created names, notes and IDs unchanged. Natural Ukrainian translations, not transliteration; avoid assembling translated strings via concatenation. Provide language selection using the supported Android locale mechanism, with compatible fallback as needed; allow follow-system, English or Ukrainian. Test both languages and text expansion. Use local date/time formatting and clearly labeled kg, seconds, repetitions. Icons/media must not require baked-in English text.

For built-in exercise names, prefer the term used for the same movement in contemporary Ukrainian coaching or physical therapy sources. Check the movement description: similar names can refer to different exercises. If no established Ukrainian term can be found, render the English name in Ukrainian letters. This review changes display labels, not stable exercise IDs or user-entered names.

## Exercise media and accessibility

Program submissions supply local still images for movement review. Use the decorative, theme-tinted neutral icon when no image is available. The localized name and instructions must convey the movement independently of the image.

For local animation experiments, the owner supplied [five test samples](../design/exercise-media/samples/): `jumping-jack-v2`, `mountain-climbers`, `push-ups`, `reverse-lunges` and `squats`. Each has an animated SVG and a GIF with the same basename. The owner identified ChatGPT Astra 6.3 as the generator and approved publishing the files in this repository. The samples are outside the Android source sets and are not bundled in the APK. Review the movements before using them as exercise guidance.

Training signals are configurable. Spoken guidance announces workout transitions independently of the short tone and vibration. It uses an installed offline Android voice; when speech is unavailable, the player explains why and its visual controls remain usable.

To replace exercise artwork on develop, open **Exercises → exercise → Change illustration**, choose a local JPEG, PNG, GIF or WebP, check the preview and tap **Save**. Back or Cancel keeps the saved picture. **Restore original illustration** returns to the bundled or personal original after confirmation; a personal exercise without an original returns to the placeholder.

During a repetition set, enter reps and optional weight directly, or use the adjacent minus and plus controls. One tap changes reps by one or weight by 0.5 kg. The form scrolls above the numeric keyboard so Confirm set stays reachable.
