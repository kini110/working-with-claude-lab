const { loadApp, readIndexHtml } = require('./setup/loadApp');

/** The inline script in <head> that applies a saved theme before first paint. */
function runHeadScript() {
  const match = readIndexHtml().match(/<head>[\s\S]*?<script>([\s\S]*?)<\/script>/);
  expect(match).not.toBeNull();
  new Function(match[1])();
}

const HOSTILE = '<img src=x onerror=alert(1)>';

describe('stored theme value is untrusted input (TODO-231, security review)', () => {
  beforeEach(() => {
    window.localStorage.clear();
    document.documentElement.removeAttribute('data-theme');
    document.body.innerHTML = '';
  });

  afterEach(() => {
    jest.restoreAllMocks();
  });

  test('head script applies a valid saved theme', () => {
    window.localStorage.setItem('theme', 'light');
    runHeadScript();
    expect(document.documentElement.getAttribute('data-theme')).toBe('light');
  });

  test('head script ignores a hostile stored value and leaves the attribute alone', () => {
    window.localStorage.setItem('theme', HOSTILE);
    runHeadScript();
    expect(document.documentElement.hasAttribute('data-theme')).toBe(false);
    expect(document.querySelector('img')).toBeNull();
  });

  test('head script does not throw when storage is blocked', () => {
    jest.spyOn(Storage.prototype, 'getItem').mockImplementation(() => {
      throw new Error('blocked');
    });
    expect(() => runHeadScript()).not.toThrow();
    expect(document.documentElement.hasAttribute('data-theme')).toBe(false);
  });

  test('app falls back to dark and injects nothing when the stored value is hostile', async () => {
    window.localStorage.setItem('theme', HOSTILE);
    const { document: doc } = await loadApp();
    expect(doc.documentElement.getAttribute('data-theme')).toBe('dark');
    expect(doc.getElementById('theme-toggle').textContent).toBe('Light theme');
    expect(doc.querySelector('img')).toBeNull();
  });

  test('app keeps working when storage is blocked: toggling still changes the theme', async () => {
    const { document: doc } = await loadApp();
    jest.spyOn(Storage.prototype, 'setItem').mockImplementation(() => {
      throw new Error('blocked');
    });
    expect(() => doc.getElementById('theme-toggle').click()).not.toThrow();
    expect(doc.documentElement.getAttribute('data-theme')).toBe('light');
  });
});
