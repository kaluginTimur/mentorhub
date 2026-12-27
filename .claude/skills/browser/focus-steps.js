async page => {
  // A template: the skill `browser` (Keyboard and focus steps) says how a run copies it. Only the part between the marks
  // is written per run.
  page.setDefaultTimeout(5000);
  const rows = [];
  // For the report only: the verdict compares elements, since two of them can have the same name.
  const focused = () => page.evaluate(() => {
    const e = document.activeElement;
    if (!e || e === document.body) return 'body';
    const labelledby = (e.getAttribute('aria-labelledby') || '').split(' ').map(id => document.getElementById(id)?.innerText || '').join(' ').trim();
    const name = labelledby || e.getAttribute('aria-label') || e.labels?.[0]?.innerText || e.innerText || '';
    return `${e.getAttribute('role') || e.tagName.toLowerCase()} "${name.trim().replace(/\s+/g, ' ')}"`;
  });
  const has = expected => expected.evaluateAll(all => ({ count: all.length, focus: all.length === 1 && all[0] === document.activeElement }));
  // PASS needs the expected element to get the focus and to keep it; anything else is FAIL with the element that has it.
  const judge = async expected => {
    let found;
    for (let i = 0; i < 30; i++) {
      found = await has(expected);
      if (found.focus) {
        await page.waitForTimeout(400);
        found = await has(expected);
        if (found.focus) return { verdict: 'PASS', actual: await focused() };
      }
      await page.waitForTimeout(100);
    }
    if (found.count > 1) throw new Error(`the expected locator matches ${found.count} elements`);
    return { verdict: 'FAIL', actual: await focused() };
  };
  let proven = 0; // keys of the current step that were seen to do something
  // `act` reaches the state. Whatever throws, there or in the check, makes this step NOT RUN and keeps the others.
  const step = async (n, expected, act) => {
    proven = 0;
    try {
      await page.evaluate(mark => mark, `STEP ${n}`); // shows in the trace where the step starts
      await act();
      if (!proven && n !== 'control') throw new Error('no key of this step was seen to do anything: use press or move');
      rows.push({ step: n, ...(await judge(expected)), expected: String(expected) });
    } catch (error) {
      rows.push({ step: n, verdict: 'NOT RUN', expected: String(expected), actual: String(error.message).split('\n')[0] });
    }
  };
  // The states a key can lead to.
  const shown = locator => ({ locator, state: 'visible' });
  const gone = locator => ({ locator, state: 'hidden' });
  // A key that acts. It names the state it leads to, which must not hold before the key and must come after it: without
  // that, a key that did nothing would leave the focus where it was, and the step would pass.
  const press = async (key, to) => {
    if (!to?.locator) throw new Error(`press ${key} names no state it leads to`);
    if ((await to.locator.isVisible()) === (to.state === 'visible')) throw new Error(`before ${key}, ${to.locator} was already ${to.state}`);
    await page.keyboard.press(key);
    await to.locator.waitFor({ state: to.state });
    proven++;
  };
  // A key that only moves the focus, such as Tab or an arrow: the focus must leave the element that had it.
  const move = async key => {
    const before = await page.evaluateHandle(() => document.activeElement);
    await page.keyboard.press(key);
    await page.waitForFunction(e => document.activeElement !== e, before);
    proven++;
  };
  const button = name => page.getByRole('button', { name, exact: true });
  const item = name => page.getByRole('menuitem', { name, exact: true });
  const dialog = page.getByRole('dialog');

  // STEPS, with the numbers and the expected elements of the brief. Two examples, to be replaced:
  // await step(1, button('Actions for <name>'), async () => {
  //   await page.goto('http://localhost:4200/tracks/<id>');
  //   await button('Actions for <name>').focus();
  //   await press('Enter', shown(item('End enrollment')));
  //   await item('End enrollment').focus();
  //   await press('Enter', shown(dialog));
  //   await press('Escape', gone(dialog));
  // });
  // await step(2, button('Next page'), async () => {
  //   await button('Next page').focus();
  //   await press('Enter', shown(page.getByText('Page 2 of 3')));
  // });
  // END OF STEPS

  // The control: the same check on a focus dropped on purpose. It must give FAIL with "body", or the whole run is void.
  await step('control', page.locator('html'), async () => {
    await page.evaluate(() => document.activeElement.blur());
  });
  return rows;
}
