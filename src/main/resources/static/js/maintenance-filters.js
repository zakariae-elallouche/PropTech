'use strict';

document.addEventListener('DOMContentLoaded', () => {
  initTableFilter('incidents-table-root');
  initTableFilter('interventions-table-root');
  initIncidentPreview();
});

function initTableFilter(rootId) {
  const root = document.getElementById(rootId);
  if (!root) {
    return;
  }

  const searchInput = root.querySelector('[data-filter-search]');
  const selects = Array.from(root.querySelectorAll('[data-filter-select]'));
  const rows = Array.from(root.querySelectorAll('tbody tr[data-row]'));
  const countEl = root.querySelector('[data-filter-count]');
  const emptyFiltered = root.querySelector('[data-filter-empty]');

  if (!rows.length) {
    return;
  }

  const applyFilter = () => {
    const query = (searchInput ? searchInput.value : '').trim().toLowerCase();
    const activeSelects = selects
      .map(select => ({
        attr: select.getAttribute('data-filter-select'),
        value: select.value.trim().toUpperCase()
      }))
      .filter(f => f.value !== '');

    let visible = 0;
    for (const row of rows) {
      const haystack = (row.getAttribute('data-search') || row.textContent || '').toLowerCase();
      const matchesText = !query || haystack.includes(query);
      const matchesSelects = activeSelects.every(f => {
        const rowVal = (row.getAttribute(`data-${f.attr}`) || '').toUpperCase();
        return rowVal === f.value;
      });

      const show = matchesText && matchesSelects;
      row.hidden = !show;
      if (show) {
        visible += 1;
      }
    }

    if (countEl) {
      const noun = countEl.getAttribute('data-noun') || 'element(s)';
      countEl.textContent = `${visible} ${noun}`;
    }
    if (emptyFiltered) {
      emptyFiltered.hidden = visible > 0;
    }
  };

  if (searchInput) {
    searchInput.addEventListener('input', applyFilter);
  }
  for (const select of selects) {
    select.addEventListener('change', applyFilter);
  }
}

function initIncidentPreview() {
  const form = document.getElementById('form-nouvel-incident');
  if (!form) {
    return;
  }

  const bienSelect = form.querySelector('#bienId');
  const catSelect = form.querySelector('#categorie');
  const prioSelect = form.querySelector('#priorite');

  const outBien = document.getElementById('recap-bien');
  const outCat = document.getElementById('recap-categorie');
  const outPrio = document.getElementById('recap-priorite');

  const update = () => {
    if (bienSelect && outBien) {
      const opt = bienSelect.options[bienSelect.selectedIndex];
      outBien.textContent = opt ? opt.textContent : '-';
    }
    if (catSelect && outCat) {
      outCat.textContent = catSelect.value || '-';
    }
    if (prioSelect && outPrio) {
      outPrio.textContent = prioSelect.value || '-';
    }
  };

  [bienSelect, catSelect, prioSelect].forEach(el => {
    if (el) {
      el.addEventListener('change', update);
    }
  });
  update();
}
