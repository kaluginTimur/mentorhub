# UI guidelines

Page patterns and conventions shared by screens. Styling rules are in `docs/development/frontend.md`.

## Application shell

- Route `/` and everything an active user with roles can open lives inside the shell (`frontend/src/app/features/shell/shell.ts`): a toolbar with "MentorHub", a link to each section the user's permissions, or their own data such as an enrollment, allow, and the account menu, then the routed page. A section's link is marked as the current page on all of its routes.
- Each page has one `h1`.

## Pages outside the shell

The access screens (`frontend/src/app/features/access/access-screen.ts`) and the public invitation landing page share one layout: a centered card without the account menu, an `h1` focused on open, a text and the actions. "Sign out" appears where a signed-in visitor has to leave or switch accounts.

## States

- A failed load shows the shared unavailable card with Retry (`frontend/src/app/shared/unavailable/unavailable.ts`) in place of the page's content, through the redirect the frontend guide describes; a startup failure shows it as a full page.

## Pages and dialogs

- List page (for example `/users`): `h1`, a filter row (search applied 300 ms after typing stops, selects), a table with column headers and stable column widths across pages (responsive cards below `md`), a paginator without a page-size selector. When the order can be chosen, the headers of the sortable columns are buttons, a name starting from A and a date from the latest, with no unsorted state; below `md` a "Sort by" select offers the same orders. While loading, a labelled progress bar shows and the previous rows stay. Empty: a message, with "Clear filters" when filters are set. A short list without paging (for example `/tracks`) may show a grid of cards instead of the table: one card per item with its title as the link, the same filter row and the same loading, empty and failure states.
- Detail page (for example `/users/{id}`): a back link to the list (with its last query), `h1` with a status chip, action and alert banner where applicable, cards with `h2` headings. Not found is a page with a link back; a failed load is the unavailable card.
- Dialogs: a title, the content, "Cancel" and the confirming action. Focus moves to the first field, is trapped, and returns to the opener. Confirmation dialogs name the object ("Enable <name>?"). Forms in dialogs show server field errors under their fields and keep the dialog open.
- Chips are display only: a chip set with a label uses `role="list"` and its chips `role="listitem"` (the default `presentation` role must not carry a label).
- Snackbars: "Dismiss" action; success messages are polite, conflict (409) messages are assertive.
- Color never carries meaning alone: a state shown in the error color also says it in words.
- A control disabled for a reason the user should read stays focusable (`disabledInteractive` or `aria-disabled="true"`) and is linked to a visible hint with `aria-describedby`.
- An icon button's hint is the tooltip of `shared/ui`, shown on hover and keyboard focus; never a CSS-only tooltip.
