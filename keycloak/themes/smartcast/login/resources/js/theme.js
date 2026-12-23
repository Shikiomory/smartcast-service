(() => {
  const key = 'vueuse-color-scheme'
  const root = document.documentElement
  const system = window.matchMedia('(prefers-color-scheme: dark)')

  function applyTheme() {
    const mode = localStorage.getItem(key)

    const dark = mode === 'dark' ||
        (mode !== 'light' && system.matches)

    root.dataset.scTheme = dark ? 'dark' : 'light'
    root.classList.toggle('pf-v5-theme-dark', dark)
    root.classList.toggle('pf-v6-theme-dark', dark)
  }

  applyTheme()

  system.addEventListener('change', applyTheme)
  window.addEventListener('pageshow', applyTheme)
  window.addEventListener('storage', applyTheme)
})()