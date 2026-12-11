    (function () {
      var buttons = document.querySelectorAll('.lang-btn');
      var sections = document.querySelectorAll('.faq-section');
      buttons.forEach(function (button) {
        button.addEventListener('click', function () {
          var lang = button.dataset.lang;
          buttons.forEach(function (item) { item.classList.toggle('active', item === button); });
          sections.forEach(function (section) { section.hidden = section.dataset.lang !== lang; });
        });
      });
    })();
  
