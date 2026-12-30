/*
 * Local no-op stub for translate.js.
 * External translation services and network calls are disabled.
 */
(function (global) {
  if (typeof global.translate === 'object' && global.translate !== null) {
    return;
  }
  var currentLang = 'chinese_simplified';
  global.translate = {
    version: 'disabled-local-stub',
    language: {
      local: 'chinese_simplified',
      setLocal: function (lang) {
        if (typeof lang === 'string' && lang) {
          this.local = lang;
          currentLang = lang;
        }
      },
      getLocal: function () {
        return this.local;
      },
      getCurrent: function () {
        return currentLang;
      }
    },
    service: {
      use: function () {}
    },
    nomenclature: {
      append: function () {}
    },
    listener: {
      start: function () {}
    },
    selectLanguageTag: {
      show: false,
      render: function () {}
    },
    changeLanguage: function (lang) {
      if (typeof lang === 'string' && lang) {
        currentLang = lang;
      }
    },
    execute: function () {}
  };
})(typeof window !== 'undefined' ? window : this);
