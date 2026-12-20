# Account dropdown design

## Intent

Let signed-in users reach their profile and sign out directly from the username control in the header, without opening the account page and scrolling to the sign-out action.

## Scope

- Replace the authenticated username link with a button that opens a compact dropdown.
- Include a Profile link to `/account` and a Sign out action that reuses the existing session sign-out behavior.
- Close the dropdown on Escape, outside click, when focus leaves it, or after choosing an item; preserve keyboard focus and the existing bilingual UI.
- Keep the account page's existing sign-out action and all current navigation permissions unchanged.
- Do not add more account actions, dependencies, or backend changes.

## Approaches

- **Simple disclosure/popover (selected):** ordinary link and button in a small popover, navigable with Tab. Fits two actions and uses familiar browser focus behavior.
- **Full ARIA menu:** arrow-key navigation and menu roles. Adds interaction and accessibility complexity without enough items to justify it.

## Implementation calls

Use the existing session `signOut` action and route to `/` after sign-out. Keep the profile chip's visual treatment, add a dropdown indicator and open state, and support narrow viewports. No account data or authentication rules change.
