const { loadApp } = require('./setup/loadApp');

function themeOf(doc) {
  return doc.documentElement.getAttribute('data-theme');
}

describe('theme toggle (TODO-231)', () => {
  beforeEach(() => {
    window.localStorage.clear();
    document.documentElement.removeAttribute('data-theme');
    delete window.matchMedia;
  });

  test('AC-1: the header has a theme-toggle button that switches the theme and names the next one', async () => {
    const { document: doc } = await loadApp();
    const button = doc.getElementById('theme-toggle');

    expect(button).not.toBeNull();
    expect(doc.getElementById('app-header').contains(button)).toBe(true);
    expect(themeOf(doc)).toBe('dark');
    expect(button.textContent).toBe('Light theme');

    button.click();
    expect(themeOf(doc)).toBe('light');
    expect(button.textContent).toBe('Dark theme');

    button.click();
    expect(themeOf(doc)).toBe('dark');
    expect(button.textContent).toBe('Light theme');
  });

  test('AC-2: the theme is a data-theme attribute on <html> and the charts keep colour out of the markup', async () => {
    const { document: doc } = await loadApp();
    doc.getElementById('theme-toggle').click();

    expect(themeOf(doc)).toBe('light');
    const svgs = [doc.getElementById('chart-on-time'), doc.getElementById('chart-tickets')];
    svgs.forEach((svg) => {
      expect(svg.querySelectorAll('rect.bar').length).toBeGreaterThan(0);
      svg.querySelectorAll('rect, text').forEach((el) => {
        expect(el.hasAttribute('fill')).toBe(false);
        expect(el.hasAttribute('style')).toBe(false);
      });
    });
  });

  test('AC-3: the choice is saved in localStorage and restored on load', async () => {
    const first = await loadApp();
    first.document.getElementById('theme-toggle').click();
    expect(window.localStorage.getItem('theme')).toBe('light');

    document.documentElement.removeAttribute('data-theme');
    const second = await loadApp();
    expect(themeOf(second.document)).toBe('light');
    expect(second.document.getElementById('theme-toggle').textContent).toBe('Dark theme');
  });

  test('AC-3: an unknown stored value is ignored', async () => {
    window.localStorage.setItem('theme', 'purple');
    const { document: doc } = await loadApp();
    expect(themeOf(doc)).toBe('dark');
  });

  test('AC-4: with nothing stored the theme is dark, even if the OS prefers light', async () => {
    window.matchMedia = (query) => ({
      matches: query.indexOf('light') !== -1,
      media: query,
      addEventListener() {},
      removeEventListener() {}
    });
    const { document: doc } = await loadApp();
    expect(window.localStorage.getItem('theme')).toBeNull();
    expect(themeOf(doc)).toBe('dark');
  });
});
