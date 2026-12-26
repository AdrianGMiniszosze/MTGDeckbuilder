(function () {
  try {
    var theme = localStorage.getItem('mtg.theme');
    if (theme === 'arcane' || theme === 'obsidian') {
      document.documentElement.dataset.theme = theme;
    }
  } catch (error) {
    /* storage unavailable */
  }
})();
