import { todayIn } from './today';

describe('todayIn', () => {
  // 20:00 UTC on 7 Dec is already 8 Dec in Yekaterinburg (UTC+5), still 7 Dec in Lisbon (UTC+0).
  const moment = new Date('2026-12-07T20:00:00Z');

  it("reads the date of the given zone, not the browser's", () => {
    expect(todayIn('Asia/Yekaterinburg', moment)).toBe('2026-12-08');
    expect(todayIn('Europe/Lisbon', moment)).toBe('2026-12-07');
  });
});
