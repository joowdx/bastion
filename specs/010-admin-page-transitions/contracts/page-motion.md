# Contract: Page Motion

What the owner sees for each change. The [data-model.md](../data-model.md) `PageMotions` decides
which row applies; [research.md](../research.md) R3 has the timing.

| Change | Layout | Animations on | Animations off |
|--------|--------|---------------|----------------|
| Home → category | one pane | `FORWARD` | instant |
| Category → home (header back, back button, fallback) | one pane | `BACK` | instant |
| Back gesture held part-way (API 34+) | one pane | page follows finger, home behind | gesture ignored until release; then instant |
| Back gesture cancelled | one pane | page settles back, state kept | n/a |
| Category → other category | two panes | `FADE` in page area; list still | instant |
| One pane ↔ two panes (rotate, resize) | either | instant, page and its state kept | instant |
| Setup step → later step | setup | `FORWARD` on the body | instant |
| Any setup step ↔ Failed | setup | `FADE` on the body | instant |
| Setup retry to an earlier step | setup | `FADE` on the body | instant |

## Rules

- Duration 300 ms at 1×, scaled by the device's animator scale.
- Leaving content ignores touches from the start of the change.
- The new admin page's title is announced once by screen readers.
- "Trailing" follows layout direction.
- Back destinations, page content and kiosk screens are unchanged.
