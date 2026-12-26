import { holdDialogFocus } from './dialog-focus';

describe('the focus of the opener of a dialog', () => {
  const byId = (id: string) => document.getElementById(id)!;
  const render = () => {
    document.body.innerHTML = `
      <div data-focus-region>
        <h2 tabindex="-1" data-focus-fallback>Heading</h2>
        <ul>
          <li id="item" data-focus-item><button id="opener">Open</button></li>
        </ul>
        <input />
      </div>`;
    byId('opener').focus();
  };
  // a mutation observer reports after the change, in a microtask
  const change = async (mutate: () => void) => {
    mutate();
    await Promise.resolve();
  };
  const replaceOpener = () =>
    (byId('item').innerHTML = '<button id="next" data-focus-replacement>Next</button>');

  afterEach(() => {
    holdDialogFocus();
    document.body.innerHTML = '';
  });

  it('goes to the replacement of an opener that goes after the dialog has closed', async () => {
    render();
    holdDialogFocus()();
    await change(replaceOpener);
    expect(document.activeElement).toBe(byId('next'));
  });

  it('goes to the replacement of an opener that went while the dialog was open', () => {
    render();
    const closed = holdDialogFocus();
    replaceOpener();
    closed();
    expect(document.activeElement).toBe(byId('next'));
  });

  // `hlmBtn` on the same element takes the trigger's `data-slot`
  it('goes back to the button of the open menu, whatever its data-slot says', () => {
    render();
    byId('opener').setAttribute('data-slot', 'button');
    byId('opener').setAttribute('aria-haspopup', 'menu');
    byId('opener').setAttribute('aria-expanded', 'true');
    document.querySelector('input')!.focus(); // the menu item

    holdDialogFocus();

    expect(document.activeElement).toBe(byId('opener'));
  });

  it('goes back to the button of the open popover, whatever its data-slot says', () => {
    render();
    byId('opener').setAttribute('data-slot', 'button');
    byId('opener').setAttribute('aria-haspopup', 'dialog');
    byId('opener').setAttribute('aria-expanded', 'true');
    document.body.insertAdjacentHTML(
      'beforeend',
      '<div data-slot="popover-content"><button id="action">Remove</button></div>',
    );
    byId('action').focus();

    holdDialogFocus();

    expect(document.activeElement).toBe(byId('opener'));
  });

  // a disabled button stands for one that is hidden at this width, which jsdom cannot tell
  it('goes to the first replacement of the item name that takes it', async () => {
    render();
    byId('item').setAttribute('data-focus-item', 'chosen');
    holdDialogFocus()();
    await change(() => {
      byId('opener').remove();
      byId('item').insertAdjacentHTML(
        'afterend',
        `<li><button data-focus-replacement="chosen" disabled>Hidden</button></li>
         <li><button id="next" data-focus-replacement="chosen">Shown</button></li>`,
      );
    });
    expect(document.activeElement).toBe(byId('next'));
  });

  it('is left where the user has moved it', async () => {
    render();
    holdDialogFocus()();
    document.querySelector('input')!.focus();
    await change(replaceOpener);
    expect(document.activeElement).toBe(document.querySelector('input'));
  });

  it('is not taken after the user has pressed somewhere else', async () => {
    render();
    holdDialogFocus()();
    byId('opener').blur();
    document.body.dispatchEvent(new Event('pointerdown', { bubbles: true }));
    await change(replaceOpener);
    expect(document.activeElement).toBe(document.body);
  });

  it('is not moved outside a region', async () => {
    document.body.innerHTML = '<div id="item"><button id="opener">Open</button></div>';
    byId('opener').focus();
    holdDialogFocus()();
    await change(() => byId('opener').remove());
    expect(document.activeElement).toBe(document.body);
  });
});
