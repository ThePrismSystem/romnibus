---
name: Romnibus
description: A ROM collection manager for Android handhelds, set like a printed timetable.
colors:
  ink: "#111111"
  paper: "#ffffff"
  highlighter: "#ffe14a"
  highlighter-pale: "#fff5bf"
  highlighter-edge: "#e0c235"
  connection-remark: "#3d3a26"
  rule: "#d9d9d6"
  ink-secondary: "#4a4a4a"
  ink-header: "#3b3b3b"
  ink-muted: "#6b6b6b"
  track: "#e4e4e0"
  band: "#111111"
  band-secondary: "#c9c9c9"
  band-keycap: "#8a8a8a"
  line-handheld-teal: "#077777"
  line-nintendo-red: "#c8102e"
  line-sega-blue: "#1f5fbf"
  line-playstation-violet: "#6b4fbb"
  night-ground: "#161616"
  night-ink: "#ecebe8"
  night-secondary: "#b5b3ae"
  night-rule: "#333333"
  night-band: "#000000"
  night-band-edge: "#3a3a3a"
  night-connection: "#202020"
  night-connection-remark: "#f2e6a6"
typography:
  band-title:
    fontFamily: "Archivo, Roboto, sans-serif"
    fontSize: "24sp"
    fontWeight: 800
    lineHeight: 1.1
    fontVariation: "'wdth' 75"
  screen-title:
    fontFamily: "Archivo, Roboto, sans-serif"
    fontSize: "20sp"
    fontWeight: 800
    lineHeight: 1.15
    fontVariation: "'wdth' 80"
  tab:
    fontFamily: "Archivo, Roboto, sans-serif"
    fontSize: "15sp"
    fontWeight: 700
    fontVariation: "'wdth' 85"
  body:
    fontFamily: "Archivo, Roboto, sans-serif"
    fontSize: "14sp"
    fontWeight: 400
    lineHeight: 1.4
    fontVariation: "'wdth' 85"
    fontFeature: "'tnum' 1"
  keeper:
    fontFamily: "Archivo, Roboto, sans-serif"
    fontSize: "14sp"
    fontWeight: 700
    fontVariation: "'wdth' 85"
    fontFeature: "'tnum' 1"
  connection:
    fontFamily: "Archivo, Roboto, sans-serif"
    fontSize: "13sp"
    fontWeight: 400
    fontVariation: "'wdth' 85"
    fontFeature: "'tnum' 1"
  secondary:
    fontFamily: "Archivo, Roboto, sans-serif"
    fontSize: "13sp"
    fontWeight: 400
    fontVariation: "'wdth' 85"
    fontFeature: "'tnum' 1"
  label:
    fontFamily: "Archivo, Roboto, sans-serif"
    fontSize: "12sp"
    fontWeight: 600
    fontVariation: "'wdth' 85"
    fontFeature: "'tnum' 1"
rounded:
  keycap: "4dp"
  badge: "5dp"
  control: "6dp"
  pill: "11dp"
  switch: "16dp"
spacing:
  xxs: "4dp"
  xs: "6dp"
  sm: "8dp"
  cell: "10dp"
  md: "12dp"
  lg: "16dp"
  xl: "20dp"
components:
  band-top:
    backgroundColor: "{colors.band}"
    textColor: "{colors.paper}"
    typography: "{typography.band-title}"
    height: "56dp"
    padding: "0 16dp"
  band-panel-tabs:
    backgroundColor: "{colors.band}"
    textColor: "{colors.band-secondary}"
    typography: "{typography.tab}"
    height: "48dp"
    padding: "0 12dp"
  table-row:
    backgroundColor: "{colors.paper}"
    textColor: "{colors.ink}"
    typography: "{typography.keeper}"
    height: "48dp"
    padding: "0 10dp"
  table-row-focus:
    backgroundColor: "{colors.highlighter}"
    textColor: "{colors.ink}"
  table-row-connection:
    backgroundColor: "{colors.highlighter-pale}"
    textColor: "{colors.ink}"
    typography: "{typography.connection}"
    padding: "0 10dp 0 26dp"
  button-primary:
    backgroundColor: "{colors.ink}"
    textColor: "{colors.paper}"
    typography: "{typography.keeper}"
    rounded: "{rounded.control}"
    height: "48dp"
    padding: "0 16dp"
  button-primary-focus:
    backgroundColor: "{colors.highlighter}"
    textColor: "{colors.ink}"
  button-outline:
    backgroundColor: "{colors.paper}"
    textColor: "{colors.ink}"
    rounded: "{rounded.control}"
    height: "48dp"
    padding: "0 16dp"
  chip-facet:
    backgroundColor: "{colors.paper}"
    textColor: "{colors.ink}"
    rounded: "{rounded.badge}"
    height: "32dp"
    padding: "0 10dp"
  chip-facet-selected:
    backgroundColor: "{colors.ink}"
    textColor: "{colors.paper}"
  chip-facet-focus:
    backgroundColor: "{colors.highlighter}"
    textColor: "{colors.ink}"
  platform-badge:
    textColor: "{colors.paper}"
    rounded: "{rounded.badge}"
    height: "26dp"
    padding: "0 8dp"
  platform-badge-current:
    textColor: "{colors.paper}"
    rounded: "{rounded.control}"
    height: "32dp"
    padding: "0 12dp"
  text-field:
    backgroundColor: "{colors.paper}"
    textColor: "{colors.ink}"
    typography: "{typography.body}"
    rounded: "{rounded.control}"
    height: "48dp"
    padding: "13dp 12dp"
  switch:
    backgroundColor: "{colors.paper}"
    rounded: "{rounded.switch}"
    width: "52dp"
    height: "32dp"
  hint-bar:
    backgroundColor: "{colors.paper}"
    textColor: "{colors.ink}"
    typography: "{typography.secondary}"
    height: "44dp"
    padding: "0 16dp"
  hint-badge:
    backgroundColor: "{colors.ink}"
    textColor: "{colors.paper}"
    size: "22dp"
---

# Design System: Romnibus

## Overview

The creative north star is "The Day Edition Timetable".

Romnibus is set like a printed railway timetable. Each game is one line. The keeper is set bold, the other copies hang under it as indented connections, and every fate is a footnote mark keyed at the foot of the screen. The page is white paper with black ink, framed by a black shell band, and the only colour that moves is highlighter yellow: it marks where the controller is and which rule decided. It is dense on purpose, because a first scan runs to tens of thousands of files, and it holds its place with rules, a letter index and a running count, not with cards or imagery.

The surface is a native Jetpack Compose app on the AYN Thor: a 960 by 540 dp top screen for the table and a 620 by 540 dp bottom screen for Details, Filter and Jobs, all driven by the controller. On one screen the panels become a side panel. Material 3 components sit underneath and are restyled to this grammar; nothing should read as stock Material, a launcher grid, a raw spreadsheet or a retro costume.

The night edition is the same page on an ink ground. It changes the ground, ink and rules and keeps the highlighter, the marks and the layout.

Key Characteristics:

- One line per game, keeper bold, copies indented below as connections.
- Fates are shapes in ink, solid when the user's rule decided and outlined when a fallback did.
- Highlighter yellow is the focus and the deciding rule, and nothing else.
- Black bands top and bottom carry titles, tabs and controller keycaps.
- Archivo at a narrow width, on a short ladder of sizes, with tabular figures everywhere.

## Colors

Black ink on white paper, one highlighter, and four platform line colours that never leave their badges.

### Primary

- Ink (#111111) carries all text, fate marks, rules between groups, filled buttons and the shell bands.
- Paper (#ffffff) is the ground of both screens in the day edition and the text colour on ink.

### Secondary

- Highlighter yellow (#ffe14a) fills the focused row, button, chip or letter, the deciding step in a rule trace, the active tab's 4 dp underline and the Jobs count pill. Text on it is always ink.
- Pale highlighter (#fff5bf) fills the connection rows of an opened group. Remarks on it use a warm dark (#3d3a26), and rows inside the group are divided by a darker yellow edge (#e0c235 under the focused keeper).

### Tertiary

Platform line colours appear only as the fill of platform badges in the top band: handheld teal (#077777) for GB, GBC and GBA, Nintendo red (#c8102e) for NES, SNES and N64, Sega blue (#1f5fbf) for Mega Drive, PlayStation violet (#6b4fbb) for PS1. Each carries white text at 5:1 or better.

### Neutral

- Rule grey (#d9d9d6) is the 1 dp line between rows and around the letter index.
- Secondary ink (#4a4a4a) is remarks, captions and file names that failed to match.
- Header ink (#3b3b3b) is the 12 sp column and group headers.
- Muted ink (#6b6b6b) is a step that was not reached and other inactive text.
- Track grey (#e4e4e0) is the unfilled part of a progress bar.
- On the band, secondary text is #c9c9c9, inactive tabs too, and controller keycaps are outlined in #8a8a8a.

### Night edition

Ground #161616, ink #ecebe8, secondary #b5b3ae, rules #333333, 2 dp group rules in night ink. The band is pure black (#000000), set off from the ground by a 1 dp #3a3a3a line. The focused row stays highlighter with #111111 text. An opened group sits on #202020 between 2 dp highlighter rules, with remarks in #f2e6a6.

### Named Rules

**The One Highlighter Rule.** Yellow means "you are here" or "this decided it". It never decorates, never marks a category and never becomes a glow. A screen shows one focused item in full highlighter; only the opened group's rows take the pale tint.

**The Line Colour Rule.** Platform colours live on platform badges and nowhere else. Red on a badge is the Nintendo line; it is never a warning, an error or a destructive action.

**The Ink Warning Rule.** Destructive actions are ink buttons with the cross mark and words that say what can't be undone. Failure is an outlined triangle and the word "Failed" in bold ink. Status is never colour alone.

## Typography

Display and body font: Archivo, a variable font (width 62 to 125, weight 100 to 900), with Roboto as fallback. Archivo is not on Android and must be bundled with the app as a font resource; it is SIL OFL, which is compatible with the GPLv3 app. Set the width axis through Compose font variation settings.

Character: one family at a condensed width, so long No-Intro names fit a line, with weight doing all the hierarchy work. Titles go narrower and heavier; body stays at 85% width.

### Hierarchy

- Band title (800, 24 sp, width 75%): the platform or screen name in the top band.
- Screen title (800, 20 sp, width 80%, line height 1.15): the panel heading on the bottom screen, such as the game name in Details.
- Tab (700 active, 600 inactive, 15 sp): panel tabs in the bottom band; also the label on primary buttons that end a flow.
- Body (400, 14 sp, line height 1.4): explanations and table cells. A keeper's name is 700, the focused keeper's 800.
- Connection and secondary (400, 13 sp): indented copies under a keeper, fate key counts, captions, hint bar labels.
- Label (600, 12 sp): column headers, group headers, keycaps, the letter index. 12 sp is the floor for any text.

### Named Rules

**The Tabular Figures Rule.** Every number uses tabular figures: sizes, scores, counts, steps, dates. Numbers right-align in their columns.

**The Weight Carries Rank Rule.** Hierarchy comes from weight and width, not colour or size jumps: keeper bold, copy regular, focused extra bold.

## Layout

Two screens, measured in dp. The top screen (960 by 540) stacks a 56 dp black band, the table, and a 54 dp fate key footer under a 2 dp ink rule. The bottom screen (620 by 540) stacks a 48 dp black band of panel tabs between L2 and R2 keycaps, the panel body with 20 dp side gutters and 16 dp top padding, any running job above a 2 dp rule, and a 44 dp hint bar. On one 960 by 540 screen, the table keeps the left side and the panel takes a right column with its own tab band and a Hide control; the hint bar spans the full width.

Tables are fixed-layout with percentage columns. Rows are 48 dp (Comfortable, the default; a 40 dp Compact setting exists). Cells pad 10 dp horizontally; connections indent a further 16 dp. Column headers are 30 dp tall over a 2 dp ink rule. Smaller in-panel tables, such as the rule trace, use 26 dp headers and 32 dp rows. Long lists carry a 24 dp letter index on the right edge (# and A to Z, current letter on highlighter) and a readout such as "Game 412 of 788" in the footer; D-pad left and right jump by letter.

Spacing runs 4, 6, 8, 10, 12, 16, 20 dp. Facet chip rows keep 16 dp between them so their 48 dp touch areas never overlap.

At larger system font sizes the table drops columns in order of priority (Lang first, then Size, then Remarks folds under the game name as a second line) and the band shows only the neighbouring platform badges. Rows grow to fit; they never shrink below 48 dp, and lower-priority rows drop off the screen first. When the key content of a panel (the deciding step, the focused row) would fall below the fold, the panel scrolls it into view and sums up what is above in a cue line with an up chevron ("Steps 1 to 3 left 2 copies"). A list that holds more than fits says so in its header ("2 of 4 shown").

The letter index is for the D-pad first. On touch it is a drag strip whose 48 dp touch area is the 24 dp strip plus 24 dp of the table's right margin; rows keep their own touch area outside it.

## Elevation & Depth

Flat. There are no drop shadows. Depth is made by bands and rules: the black shell band against paper, 2 dp ink rules that open and close groups, 1 dp grey rules between rows. The opened group is lifted by tint, not by shadow.

### Shadow Vocabulary

- Current badge ring (`box-shadow: 0 0 0 2px #111, 0 0 0 4px #fff`): the selected platform badge in the black band, a double outline that reads like a station roundel. It is the only ring in the system.

### Named Rules

**The Ruled Not Boxed Rule.** Groups are separated by rules, never by cards, rounded containers or shadows. A filter rule card is a bold "All of" line with clauses indented under it; "Or" is a full-width 2 dp ink rule with the word on it.

## Shapes

Mostly square: tables, bands, rows, progress bars and the panel body have no radius. Small radii belong to controls only: keycaps 4 dp, badges and chips 5 dp, buttons, inputs and selects 6 dp, controller hint pills fully round. Strokes are 1 dp for row rules, 2 dp for group rules, outlined buttons, focused chips and switch tracks.

Fate marks are drawn at 14 dp in rows and 12 dp in keys and lists, as vector shapes: filled circle keep, diamond rename, triangle move, cross quarantine, struck outlined circle won't fix, square convert. Solid means the user's rule decided; outlined means only a fallback did. Marks and glyphs scale with the font scale like text.

## Components

### Buttons

Filled and outlined ink, built for a thumb on a controller.

- Shape: gently rounded (6 dp), 48 dp tall, 16 to 24 dp side padding.
- Primary: ink fill with white 14 to 15 sp bold text. A leading mark (undo arrow, cross) may precede the label.
- Focus: the focused button takes the highlighter fill with ink text and a 2 dp ink border, extra bold.
- Outlined: 2 dp ink border on paper, ink text; used for secondary and destructive actions, which name what can't be undone.
- Labels name the action and count ("Undo this batch", "Convert 212 discs"). Start and Convert never carry a filled square.

### Chips

- Style: 32 dp visual inside a 48 dp touch target, 5 dp radius, 1 dp ink border, 14 sp semibold label with its count in 12 sp secondary ink.
- Selected: ink fill, white text, a leading tick for "Any of" or a cross for "None of".
- Focus: highlighter fill with a 2 dp ink border.

### Platform badges

Line-coloured tabs in the top band between L1 and R1 keycaps: 26 dp tall, 13 sp bold white text. The current platform is 32 dp, 15 sp extra bold, with the badge ring.

### Timetable table

The signature component. Keeper rows are bold; an opened group starts and ends with a 2 dp ink rule, its keeper row in highlighter, its copies in pale highlighter, indented and set in 13 sp, each with a remark saying why ("German isn't in your list"). Files that match nothing are set regular in secondary ink. The first column holds the fate mark; the last holds remarks. Opening a game unfolds its connections under the keeper and the highlighter moves to the focused line; that is the only motion, and Remove animations makes both instant.

### Fate key

The top screen footer: each mark with its label and count, the space consequence in bold at the right ("3.4 GB to quarantine"), the solid and outline legend in 12 sp below, and the place readout at the right.

### Rule trace

A small table in Details (Step, Rule, Result, Left). The deciding step is a highlighter row set bold; steps not reached are muted. A one-line verdict with its mark follows.

### Navigation

- Top band: title and counts on the left, context controls between L1 and R1 keycaps on the right. Selected items in the band, such as a volume or setup step, are white fills with ink text.
- Panel band: Details, Filter, Jobs between L2 and R2; the active tab is white, bold, with a 4 dp highlighter underline. A highlighter count pill marks waiting jobs.
- Hint bar: round 22 dp ink keycaps for A, B, X and Y, ink pills for Select and Start, and a drawn D-pad for Letter, each followed by its action in 13 sp. The primary action sits at the right end, bold.

### Inputs and selection

- Text field: 48 dp, 1.5 dp secondary-ink border, 6 dp radius, 14 sp text, labelled above in 13 sp bold.
- Select: a 32 dp outlined control (2 dp ink) with an up and down caret, inside a 48 dp target.
- Switch: 52 by 32 dp outlined ink track with an ink thumb, with "On" or "Off" written beside it.
- Radio: 28 dp ink ring; options are full-width ruled rows, and the focused option fills with highlighter.

### Progress

A 6 dp bar: ink fill on track grey, with the job name in bold and "1,204 of 2,980 files" right-aligned above it.

## Voice

The copy is plain and exact, in sentence case. Each string names the file, the count and the consequence. Contractions are fine. The copy has no exclamation marks, jokes, hype words, or em or en dashes. All UI text goes through the humanizer rules the repository uses.

- Buttons and hint-bar actions start with a verb and carry the count when there is one: "Move 38 files to quarantine".
- Remarks give the reason in a few plain words: "German isn't in your list".
- Counts, sizes and times are figures: "Language ruled out 2 copies". "One" stays a word only where it means "a single", as in "One disc at a time".
- A preview says that nothing has changed yet: "Nothing changes until you start."
- A move into quarantine on the same volume frees no space until the batch is emptied, and the copy says so: "The space comes back only when you empty that batch."
- An error says what happened, with the numbers, then what to do: "Not enough space on internal storage. The next disc needs 2.8 GB with staging, and 1.2 GB is free. Free 1.6 GB, for example by emptying its quarantine, then open the job and retry."
- An action that can't be undone says so beside it: "Emptied files can't be brought back."
- Sentences name who acts: "Android closed Romnibus partway through."
- Good news gets no exclamation mark: "Apply 1G1R to SNES picked up where it stopped".

### Named Rules

**The Same Words Rule.** A thing has one name on every screen. A job is called the same in the queue, the running strip, the band title and the Quarantine screen ("Clean up converted originals"), and the focused button and the Start hint use the same words ("Convert 212 discs"). Fate names, "batch", "keeper" and "Romnibus Quarantine" never get synonyms.

## Do's and Don'ts

### Do

- Do set every game on one line, keeper bold, with copies indented under it only when the group is opened.
- Do mark every fate with its shape and a word or count; solid for the user's rule, outlined for a fallback.
- Do use highlighter #ffe14a for focus and for the deciding rule, with ink text on it, in both editions.
- Do keep rows, buttons and inputs at 48 dp and text at 12 sp or larger.
- Do give long lists the letter index and a "412 of 788" readout.
- Do separate groups with 2 dp ink rules and rows with 1 dp #d9d9d6 rules.
- Do bundle Archivo and use tabular figures for every number.
- Do end the bottom screen with the hint bar and put the primary action at its right end.

### Don't

- Don't use platform colours anywhere but platform badges.
- Don't use red, or any colour, to mean danger or failure; use ink, the cross or triangle mark, and words.
- Don't put groups in cards, rounded boxes or boxes inside boxes.
- Don't use drop shadows or a glow for focus.
- Don't use emoji or Unicode symbols as icons; draw marks as vectors.
- Don't shrink rows to fit more; drop lower-priority rows or columns.
- Don't animate anything except the group unfolding and the highlighter moving.
