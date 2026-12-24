# FlowSight design system

Light through water. A cool page lit by four soft pools of colour, frosted panels floating on it, and one house graphic: many streams of money gathering at a point and fanning out again. Values live in `app/tokens.css`, the glass in `app/glass.css`, motion in `app/motion.css` and `components/motion`, Tailwind names in `tailwind.theme.ts`. The desktop app imports the same files. The dev-only gallery at `/ui-kit` shows the primitives.

## Rules

- One acting colour: `primary`. Buttons, links, the current page, the focus ring.
- Section accents (`--accent-*`) tint a page's own icon tile and stream art. They never carry text or an action.
- Put content on glass, not on the bare page. Do not put glass inside glass; use `glass-well` for a tile inside a panel.
- Radii: 6 (chips, marks), 12 (controls, inner tiles, menus), 20 (panels, bars, dialogs). Full round for pills, dots and avatars.
- Status is never colour alone: pair it with an icon or text.
- No raw hex and no arbitrary sizes in components, except the logo mark.

## Glass

| Class | Use |
|---|---|
| `glass` | A panel of content |
| `glass-tint` | The one lit panel: page header, headline figures |
| `glass-well` | A tile or field area inside a panel |
| `glass-bar` | Chrome that content scrolls under: sidebar, top bar, landing bar |
| `glass-pop` | Menus, dialogs, drawers, toasts |
| `glass-lift` | Add to a panel that should rise on hover |
| `surface-deep` | The one dark surface: sign-in panel, closing call to action |

Only `glass-bar` and `glass-pop` use `backdrop-filter`. A panel sits on page light that is already smooth, so a translucent fill looks the same without the cost of blurring on every scroll. The page light is static for the same reason. Glass turns solid when the browser has no `backdrop-filter` or the person asks for reduced transparency.

Automatic accessibility checks cannot measure text over a gradient. `components/ui/__tests__/contrast.test.mjs` does it from the tokens: every text colour on the worst blend of each fill over each pool of light, in both themes, at 4.5:1 or better. Run it after changing any colour.

## Graphics

`FlowRibbons` (`components/graphics/flow-ribbons`) is the house graphic. `count` limits how often the bright pulses travel; pages inside the app use 2 so nothing moves forever next to someone's figures. The landing page shows real captures of the app with its sample data (`components/landing/shot`), made by `npm run screenshots`; retake them when a page changes. Decorative art is `aria-hidden`: the copy beside it holds the facts.

## Colour

Text ladder: `ink`, `ink-lead`, `ink-body` (default), `ink-list`, `ink-meta` (captions), `ink-nav` (chrome only).

Charts: `chart-1` to `chart-8` are a fixed order checked for colour blindness, lightness and contrast on both themes. Assign them in order, never cycle, and fold a ninth series into "Other". Gold and sky fall just under 3:1 on white, so charts using them need visible labels. `chart-9` to `chart-15` are for labelled category dots only. Give each series a second cue: marker, dash or direct label.

## Type

Instrument Sans for h1 and h2, Inter for everything else, including all figures (tabular). Roles are `text-ty-*`; dashboards use `text-sm`, `text-xs` and `text-2xs`. Weights are 350, 400, 500 and 700.

## Motion

120 / 240 / 420 / 700 ms and 1000 ms for draws, easing `cubic-bezier(0.22, 1, 0.36, 1)`. A new page settles section by section (`page-enter`), panels reveal on scroll (`Reveal`), the current-page pill slides in the sidebar, and light and dark cross-fade. Only transform, opacity, clip-path and stroke offset animate; `Grow` is the one height exception. With reduced motion everything becomes a short fade, and pulses, tilt and lift are off.

## Layout

From `lg` up a floating sidebar holds every page and the bar floats over the scrolling content. Below that, the bar keeps a menu button and a strip of the main sections sits under it. `TitleRow` is the header of every page: section icon, h1, lead, actions, stream art.
