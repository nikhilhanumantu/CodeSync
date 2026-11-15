---
name: CodeSync Studio
colors:
  surface: '#fcf8ff'
  surface-dim: '#dbd6f7'
  surface-bright: '#fcf8ff'
  surface-container-lowest: '#ffffff'
  surface-container-low: '#f6f1ff'
  surface-container: '#f0ebff'
  surface-container-high: '#eae5ff'
  surface-container-highest: '#e4dfff'
  on-surface: '#1b1931'
  on-surface-variant: '#494456'
  inverse-surface: '#302e47'
  inverse-on-surface: '#f3eeff'
  outline: '#7a7487'
  outline-variant: '#cbc3d9'
  surface-tint: '#6a2eee'
  primary: '#5803dd'
  on-primary: '#ffffff'
  primary-container: '#7138f5'
  on-primary-container: '#e8deff'
  inverse-primary: '#cebdff'
  secondary: '#7b1fe2'
  on-secondary: '#ffffff'
  secondary-container: '#9544fd'
  on-secondary-container: '#fffbff'
  tertiary: '#004aa0'
  on-tertiary: '#ffffff'
  tertiary-container: '#0061ce'
  on-tertiary-container: '#d9e3ff'
  error: '#ba1a1a'
  on-error: '#ffffff'
  error-container: '#ffdad6'
  on-error-container: '#93000a'
  primary-fixed: '#e8ddff'
  primary-fixed-dim: '#cebdff'
  on-primary-fixed: '#21005e'
  on-primary-fixed-variant: '#5100ce'
  secondary-fixed: '#eddcff'
  secondary-fixed-dim: '#d7baff'
  on-secondary-fixed: '#290055'
  on-secondary-fixed-variant: '#6100bd'
  tertiary-fixed: '#d8e2ff'
  tertiary-fixed-dim: '#adc6ff'
  on-tertiary-fixed: '#001a41'
  on-tertiary-fixed-variant: '#004494'
  background: '#fcf8ff'
  on-background: '#1b1931'
  surface-variant: '#e4dfff'
typography:
  display-hero:
    fontFamily: Inter
    fontSize: 48px
    fontWeight: '800'
    lineHeight: 56px
    letterSpacing: -0.03em
  display-hero-mobile:
    fontFamily: Inter
    fontSize: 32px
    fontWeight: '800'
    lineHeight: 40px
    letterSpacing: -0.02em
  headline-xl:
    fontFamily: Inter
    fontSize: 28px
    fontWeight: '700'
    lineHeight: 36px
    letterSpacing: -0.02em
  headline-lg:
    fontFamily: Inter
    fontSize: 22px
    fontWeight: '700'
    lineHeight: 28px
    letterSpacing: -0.015em
  headline-md:
    fontFamily: Inter
    fontSize: 18px
    fontWeight: '600'
    lineHeight: 24px
    letterSpacing: -0.01em
  body-lg:
    fontFamily: Inter
    fontSize: 16px
    fontWeight: '400'
    lineHeight: 24px
    letterSpacing: 0em
  body-md:
    fontFamily: Inter
    fontSize: 14px
    fontWeight: '400'
    lineHeight: 20px
    letterSpacing: 0em
  body-sm:
    fontFamily: Inter
    fontSize: 12px
    fontWeight: '400'
    lineHeight: 16px
    letterSpacing: 0.01em
  code-editor:
    fontFamily: JetBrains Mono
    fontSize: 14px
    fontWeight: '500'
    lineHeight: 22px
    letterSpacing: 0em
  code-terminal:
    fontFamily: JetBrains Mono
    fontSize: 12px
    fontWeight: '400'
    lineHeight: 18px
    letterSpacing: 0.02em
  code-inline:
    fontFamily: JetBrains Mono
    fontSize: 13px
    fontWeight: '600'
    lineHeight: 18px
    letterSpacing: -0.01em
  label-md:
    fontFamily: Inter
    fontSize: 13px
    fontWeight: '600'
    lineHeight: 16px
    letterSpacing: 0.01em
  label-sm:
    fontFamily: Inter
    fontSize: 11px
    fontWeight: '600'
    lineHeight: 14px
    letterSpacing: 0.03em
  badge-cursor:
    fontFamily: Inter
    fontSize: 10px
    fontWeight: '700'
    lineHeight: 12px
    letterSpacing: 0.02em
rounded:
  sm: 0.25rem
  DEFAULT: 0.5rem
  md: 0.75rem
  lg: 1rem
  xl: 1.5rem
  full: 9999px
spacing:
  gutter: 1rem
  gutter-lg: 1.5rem
  margin: 1.5rem
  margin-mobile: 1rem
  space-2xs: 0.25rem
  space-xs: 0.375rem
  space-sm: 0.5rem
  space-md: 0.75rem
  space-lg: 1rem
  space-xl: 1.5rem
  space-2xl: 2rem
  space-3xl: 3rem
---

## Brand & Style

This design system embodies a modern, developer-first aesthetic that bridges the clarity of top-tier SaaS web applications with the dense, high-contrast utility of professional IDE workspaces. It is engineered for software engineers, engineering teams, and technical educators who require frictionless real-time collaboration without sacrificing workstation-grade productivity.

### Visual Style Movement
The design language combines **Modern Minimalist SaaS** with **Engineered Glassmorphism** and a specialized **Dual-Zone Theme Paradigm**:
- **Application Shell & Platform UI:** Clean, airy, light-lavender canvas surfaces paired with soft purple-tinted borders, crisp typography, and luminous primary action elements.
- **IDE & Code Execution Canvas:** An immersive, high-contrast dark space (`#13111C` and `#1A1726`) tuned for code ergonomics, vivid syntactic differentiation, and multiplayer presence markers (live cursor tags, multi-caret highlighting, and real-time chat overlays).
- **Tactile Details:** Subtle multi-layer ambient glows, pill badges, and refined structural borders replace heavy drop shadows to create a polished, focused workspace.

## Colors

The palette establishes clear visual separation between the platform management chrome (light, serene, focused) and code execution environments (dark, high-contrast, distraction-free).

### Core Brand & Surfaces
- **Primary (`#7138F5`):** The signature brand purple; governs primary CTA buttons, active sidebar tabs, session highlights, and key operational states.
- **Secondary (`#9747FF`):** Vibrant purple-violet used for secondary interactive states, gradient accents, active indicators, and secondary pills.
- **Accent Blue (`#4285F4`):** Electric blue for technical badges, runtime compilation info, and tertiary indicators.
- **Canvas Light (`#F7F8FF`):** Crisp lavender-white background for app shells, auth screens, and management dashboards.
- **Surface Pure (`#FFFFFF`):** High-level card backgrounds, input containers, and modal dialogs.
- **Border Subtle (`#E9E7F3`):** Soft purple-tinted outline that structures light mode surfaces without harsh contrast.
- **Text Primary (`#17152D`):** Deep dark slate delivering optimal readability across all light surfaces.
- **Text Muted (`#77758D`):** Balanced neutral for subtitles, secondary actions, and helper text.

### IDE Workspace (Dark Canvas)
- **IDE Background Base (`#13111C`):** Deep purple-slate editor frame, gutters, and terminal docks.
- **IDE Surface Raised (`#1A1726`):** Tab bars, file explorer tree rows, and panel headers.
- **IDE Border (`#28243D`):** Crisp structural dividers separating code panels and side drawers.

### Syntax Palette (JetBrains Mono Code Environment)
- **Keywords / Control Flow:** Pink Coral (`#FF7B72`)
- **Classes / Types:** Cyan Frost (`#79C0FF`)
- **Strings / Literals:** Spring Green (`#7EE787`)
- **Annotations / Decorators:** Lavender Violet (`#D2A8FF`)
- **Constants / Numbers:** Tangerine (`#FFA657`)
- **Comments:** Slate Gray (`#6E7681`)

### Multiplayer Collaboration Presence
- **User 1 (Host / Lead):** Purple `#7138F5` (Caret, pill tag, avatar ring)
- **User 2 (Collaborator):** Emerald `#10B981` (Caret, pill tag, avatar ring)
- **User 3 (Collaborator):** Azure Blue `#3B82F6` (Caret, pill tag, avatar ring)
- **User 4 (Collaborator):** Amber `#F59E0B` (Caret, pill tag, avatar ring)

## Typography

Typography balances clean SaaS readability with the exacting demands of code legibility.

- **System UI Font (`Inter`):** Applied across all web navigation, dashboards, authentication views, room management listings, and dialogs. Employs tighter negative letter spacing on headlines for an authoritative, modern feel.
- **Code & Runtime Engine (`JetBrains Mono`):** Applied inside the core code editor panes, gutter line counts, status bars, and the execution/terminal output windows. High x-height and clear ligature rendering ensure clarity during collaborative coding sessions.
- **Collaboration Badge Text (`badge-cursor`):** Micro-typography tuned specifically for real-time cursor labels, ensuring user tags remain legible even at tiny view scales.

## Layout & Spacing

The platform follows a responsive hybrid layout model structured around two distinct operational experiences:

### Dashboard & Account Platform Layout
- **Grid Architecture:** 12-column fluid grid system bounded by a max-width container of `1440px`.
- **Desktop Margins & Gutters:** `1.5rem` (`24px`) margins with `1.5rem` gutters between data cards and feature showcases.
- **Sidebar Pattern:** Persistent left navigation fixed at `240px` (collapsible to `64px` icon-only rail on tablets below `1024px`).
- **Mobile Handheld:** Outer margins condense to `1rem` (`16px`), single-column fluid stacking for project cards, rooms, and settings lists.

### IDE Workspace Layout
- **Panels & Docking:** Multi-panel horizontal flex dock partitioned into:
  - **Tool Strip Rail:** Compact icon dock at `48px`.
  - **File Tree / Drawer:** Collapsible left dock at `260px` default.
  - **Editor Viewport:** Dynamic flex-grow canvas with tab strip header.
  - **Right Panel (Collaborators & Chat):** Fixed `280px` drawer, toggleable.
  - **Bottom Dock (Terminal / Console):** Height-resizable pane default at `220px`.
- **Internal Density:** Editor components rely on compact vertical spacing (`space-xs` and `space-sm`) to maximize visible lines of code.

## Elevation & Depth

This system avoids heavy, muddy drop shadows. Visual depth is established through **tonal layering**, **fine chromatic borders**, and **subtle purple-tinted ambient glow effects**.

### Depth Layers
- **Base Canvas (Level 0):** Neutral backdrop (`#F7F8FF` in shell; `#13111C` in code editor).
- **Surface Cards & Editor Docks (Level 1):** Solid white `#FFFFFF` with outline `1px solid #E9E7F3` in light shell; `#1A1726` with border `1px solid #28243D` in IDE.
- **Interactive Hover & Dropdowns (Level 2):** Subtle elevation using tinted ambient shadow:
  `box-shadow: 0 4px 20px -2px rgba(113, 56, 245, 0.08), 0 2px 6px -1px rgba(23, 21, 45, 0.04);`
- **Modals, Floating Cursors & Overlays (Level 3):**
  `box-shadow: 0 12px 32px -4px rgba(113, 56, 245, 0.16), 0 4px 12px -2px rgba(23, 21, 45, 0.06);`

### Glassmorphism Treatment
Floating headers, IDE status bars, and active room tags employ backdrop blur:
`background: rgba(255, 255, 255, 0.85); backdrop-filter: blur(12px); -webkit-backdrop-filter: blur(12px);` (Light)
`background: rgba(26, 23, 38, 0.90); backdrop-filter: blur(12px); -webkit-backdrop-filter: blur(12px);` (Dark IDE)

## Shapes

The design uses a refined curvature scale (`roundedness: 2`) that softens the analytical rigidity of developer tools while keeping interactive controls crisp.

- **Micro Controls & Badges (`rounded-md` / 6px):** Code tags, presence badges, dropdown option items, and inline code blocks.
- **Inputs & Standard Buttons (`rounded-lg` / 10px):** Form input fields, standard button components, and tab pills.
- **Cards & IDE Viewports (`rounded-xl` / 16px):** Project cards, room tiles, and the unified outer frame of the dark IDE code editor.
- **Presence Cursors & Status Pills (`rounded-full` / 9999px):** Multiplayer avatar status chips, online indicators, and quick-filter pills.

## Components

### Buttons
- **Primary Action Button:** Gradient background from `#7138F5` to `#9747FF`, text `#FFFFFF`, rounded `10px`, height `40px` (or `48px` for hero CTAs). Box shadow: `0 4px 14px rgba(113, 56, 245, 0.30)`. Hover: 4% brightness lift and `translateY(-1px)`.
- **Secondary / Ghost Button:** Transparent background, `1px solid #E9E7F3`, text `#17152D`. Hover: `#F3F1FD` background with `#7138F5` text.
- **IDE Run & Stop Controls:**
  - *Run:* Solid Emerald `#10B981` background with white icon/text, pill or `8px` radius.
  - *Stop:* Ruby Crimson `#EF4444` background or outline with matching icon.

### Input Fields
- White background (`#FFFFFF`) with subtle purple border (`1px solid #E9E7F3`), text `#17152D`, placeholder `#A5A3B8`.
- Focus state: Border color changes to `#7138F5` with outer glow ring `0 0 0 3px rgba(113, 56, 245, 0.15)`.

### Cards & Project Tiles
- High-level containers with `#FFFFFF` background, `16px` border-radius, `1px solid #E9E7F3`.
- Hover state transitions to border `#D2CBFD` with a soft purple ambient shadow. Internal header includes room/project title, language badge, and collaborator avatars stacked with negative overlap (`-space-xs`).

### Multi-User Collaborative Presence Cursors
- Floating vertical line caret (2px width) tinted to active user color.
- Attached solid badge at top-right of cursor position with user name in `badge-cursor` typography, rounded `4px`, padding `2px 6px`, contrasting white text.

### File Explorer & Tabs (Dark IDE)
- **Active Tab:** Surface `#13111C`, border-top `2px solid #7138F5`, text `#FFFFFF`, file icon colored by extension (`.java` orange, `.xml` cyan).
- **Inactive Tab:** Surface `#1A1726`, text `#77758D`, border-right `1px solid #28243D`.
- **File Row:** Padding `6px 12px`, rounded `6px`. Selected row: background `rgba(113, 56, 245, 0.20)` with text `#FFFFFF`.

### Terminal & Execution Window
- Integrated bottom pane with tabbed navigation (Terminal, Output, Problems, Execution).
- Background `#13111C`, text `#F7F8FF`, with green prompt indicators (`>`) and success status messages highlighted in `#7EE787`.